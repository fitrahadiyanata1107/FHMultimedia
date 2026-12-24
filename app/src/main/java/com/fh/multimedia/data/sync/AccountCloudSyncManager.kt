package com.fh.multimedia.data.sync

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.util.Log
import com.fh.multimedia.data.local.AppPreferencesRepository
import com.fh.multimedia.data.model.AccountSyncSnapshot
import com.google.gson.Gson
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

data class AccountSyncUiState(
    val isSignedIn: Boolean = false,
    val email: String = "",
    val displayName: String = "",
    val isSyncing: Boolean = false,
    val discoveredPeersCount: Int = 0,
    val lastSyncedAtMillis: Long = 0L,
    val statusMessage: String = "Masuk dengan akun Google untuk sinkronisasi history & bookmark antar perangkat"
)

/**
 * Cross-device Google Account Sync engine for FH Multimedia.
 *
 * When two or more Android devices sign in with the same Google account:
 * 1) Automatically discovers peer devices on the same Wi-Fi network via Android NsdManager (_fhmultimediasync._tcp)
 *    matching the exact account SHA-256 hash and performs bidirectional timestamped merge of all
 *    Comic/Novel/Video History, Bookmarks, Favorites, Watchlist, and Search History.
 * 2) Optionally syncs to any HTTPS Cloud Sync JSON endpoint (e.g., Firebase RTDB / Cloudflare Worker / WebDAV)
 *    so sync works across cellular networks as well.
 */
class AccountCloudSyncManager(
    context: Context,
    private val prefsRepository: AppPreferencesRepository,
    okHttpClient: OkHttpClient
) {
    private val appContext = context.applicationContext
    private val gson = Gson()
    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val syncMutex = Mutex()
    private val syncClient = okHttpClient.newBuilder()
        .connectTimeout(5, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .callTimeout(18, TimeUnit.SECONDS)
        .build()

    private val _state = MutableStateFlow(AccountSyncUiState())
    val state: StateFlow<AccountSyncUiState> = _state.asStateFlow()

    private val nsdManager by lazy { appContext.getSystemService(Context.NSD_SERVICE) as? NsdManager }
    private val discoveredPeers = ConcurrentHashMap<String, Pair<String, Int>>()

    private var serverSocket: ServerSocket? = null
    private var serverJob: Job? = null
    private var debounceSyncJob: Job? = null
    private var registeredServiceName: String? = null
    private var activeEmail: String = ""
    private var activeHash: String = ""
    private var activeCloudUrl: String = ""

    private var registrationListener: NsdManager.RegistrationListener? = null
    private var discoveryListener: NsdManager.DiscoveryListener? = null

    init {
        prefsRepository.onLocalDataMutated = {
            if (activeEmail.isNotBlank()) {
                debounceSyncJob?.cancel()
                debounceSyncJob = scope.launch {
                    delay(1400.milliseconds)
                    syncNow(silent = true)
                }
            }
        }
    }

    fun onPreferencesUpdated(email: String, displayName: String, cloudUrl: String, autoSync: Boolean, lastSynced: Long) {
        val cleanEmail = email.trim().lowercase()
        activeCloudUrl = cloudUrl.trim()
        if (cleanEmail.isBlank()) {
            if (activeEmail.isNotBlank()) {
                stopPeerSyncService()
            }
            activeEmail = ""
            activeHash = ""
            _state.value = AccountSyncUiState(
                isSignedIn = false,
                statusMessage = "Belum masuk akun Google"
            )
            return
        }

        val newHash = sha256Hex("fh_multimedia_sync_v2:$cleanEmail")
        val changedAccount = newHash != activeHash
        activeEmail = cleanEmail
        activeHash = newHash
        _state.value = _state.value.copy(
            isSignedIn = true,
            email = cleanEmail,
            displayName = displayName.ifBlank { cleanEmail.substringBefore("@") },
            lastSyncedAtMillis = maxOf(_state.value.lastSyncedAtMillis, lastSynced),
            statusMessage = if (changedAccount) "Terhubung ke $cleanEmail • Mencari perangkat..." else _state.value.statusMessage
        )

        if (changedAccount && autoSync) {
            startPeerSyncService(newHash)
            scope.launch {
                delay(700.milliseconds)
                syncNow(silent = true)
            }
        } else if (!autoSync) {
            stopPeerSyncService()
        }
    }

    suspend fun signInGoogleAccount(email: String, displayName: String) {
        val cleanEmail = email.trim().lowercase()
        if (cleanEmail.isBlank()) return
        val name = displayName.ifBlank { cleanEmail.substringBefore("@") }
        prefsRepository.updatePreferences {
            it.copy(
                googleAccountEmail = cleanEmail,
                googleAccountName = name,
                autoCloudSync = true
            )
        }
        onPreferencesUpdated(
            email = cleanEmail,
            displayName = name,
            cloudUrl = activeCloudUrl,
            autoSync = true,
            lastSynced = _state.value.lastSyncedAtMillis
        )
        syncNow(silent = false)
    }

    suspend fun signOutGoogleAccount() {
        stopPeerSyncService()
        prefsRepository.updatePreferences {
            it.copy(
                googleAccountEmail = "",
                googleAccountName = "",
                lastSyncedAtMillis = 0L
            )
        }
        _state.value = AccountSyncUiState(isSignedIn = false, statusMessage = "Keluar dari akun Google")
    }

    suspend fun syncNow(silent: Boolean = false) = withContext(Dispatchers.IO) {
        if (activeEmail.isBlank() || activeHash.isBlank()) return@withContext
        syncMutex.lock()
        try {
            if (!silent) {
                _state.value = _state.value.copy(isSyncing = true, statusMessage = "Menyinkronkan data akun...")
            }
            var localSnap = prefsRepository.exportAccountSnapshot(activeEmail, activeHash)
            var syncedTargets = 0

            // 1. Sync with discovered Wi-Fi peers signed into the exact same Google account
            val peersSnapshot = discoveredPeers.values.toList()
            for ((host, port) in peersSnapshot) {
                val remoteResp = postSnapshotToPeer(host, port, localSnap)
                if (remoteResp != null && remoteResp.accountHash == activeHash) {
                    localSnap = prefsRepository.mergeAccountSnapshot(remoteResp)
                    syncedTargets++
                }
            }

            // 2. Sync with optional user-configured HTTPS Cloud JSON endpoint (Firebase RTDB / Worker)
            val cloudEndpoint = resolveCloudEndpoint(activeCloudUrl, activeHash)
            if (cloudEndpoint != null) {
                val remoteCloud = fetchCloudSnapshot(cloudEndpoint)
                if (remoteCloud != null && remoteCloud.accountHash == activeHash) {
                    localSnap = prefsRepository.mergeAccountSnapshot(remoteCloud)
                }
                if (putCloudSnapshot(cloudEndpoint, localSnap)) {
                    syncedTargets++
                }
            }

            val now = System.currentTimeMillis()
            val msg = when {
                syncedTargets > 0 -> "Tersinkron ke $syncedTargets sumber (${localSnap.history.size} riwayat komik, ${localSnap.bookmarks.size} bookmark, ${localSnap.videoHistory.size} video, ${localSnap.novelHistory.size} novel)"
                peersSnapshot.isEmpty() && cloudEndpoint == null -> "Aktif ($activeEmail) • Buka akun yang sama di perangkat lain di Wi-Fi ini"
                else -> "Data akun siap ($activeEmail)"
            }
            _state.value = _state.value.copy(
                isSyncing = false,
                discoveredPeersCount = peersSnapshot.size,
                lastSyncedAtMillis = now,
                statusMessage = msg
            )
        } catch (t: Throwable) {
            Log.w("FhSync", "Sync error: ${t.message}")
            _state.value = _state.value.copy(
                isSyncing = false,
                statusMessage = "Sinkronisasi tertunda: ${t.message?.take(60) ?: "cek jaringan"}"
            )
        } finally {
            syncMutex.unlock()
        }
    }

    private fun startPeerSyncService(accountHash: String) {
        stopPeerSyncService()
        serverJob = scope.launch {
            runCatching {
                val srv = ServerSocket(0)
                serverSocket = srv
                val boundPort = srv.localPort
                registerNsdService(accountHash, boundPort)
                startNsdDiscovery(accountHash)
                Log.i("FhSync", "Peer sync listener started on port=$boundPort hash=${accountHash.take(8)}")
                while (!srv.isClosed) {
                    val client = runCatching { srv.accept() }.getOrNull() ?: break
                    launch { handleIncomingPeerSocket(client) }
                }
            }.onFailure {
                Log.w("FhSync", "Peer server init skipped: ${it.message}")
            }
        }
    }

    private suspend fun handleIncomingPeerSocket(socket: Socket) {
        runCatching {
            socket.soTimeout = 8000
            socket.use { s ->
                val input = BufferedInputStream(s.getInputStream())
                val rawBytes = input.readBytes()
                val reqStr = rawBytes.toString(Charsets.UTF_8)
                val bodyStart = reqStr.indexOf("\r\n\r\n")
                val jsonBody = if (bodyStart >= 0) reqStr.substring(bodyStart + 4).trim() else reqStr.trim()
                val remoteSnap = runCatching { gson.fromJson(jsonBody, AccountSyncSnapshot::class.java) }.getOrNull()
                val responseJson = if (remoteSnap != null && remoteSnap.accountHash == activeHash && activeHash.isNotBlank()) {
                    val merged = prefsRepository.mergeAccountSnapshot(remoteSnap)
                    _state.value = _state.value.copy(
                        lastSyncedAtMillis = System.currentTimeMillis(),
                        statusMessage = "Tersinkron otomatis dari perangkat lain (${merged.history.size} komik, ${merged.bookmarks.size} bookmark)"
                    )
                    gson.toJson(merged)
                } else {
                    "{}"
                }
                val respBytes = responseJson.toByteArray(Charsets.UTF_8)
                val header = "HTTP/1.1 200 OK\r\nContent-Type: application/json\r\nContent-Length: ${respBytes.size}\r\nConnection: close\r\n\r\n"
                val out = BufferedOutputStream(s.getOutputStream())
                out.write(header.toByteArray(Charsets.UTF_8))
                out.write(respBytes)
                out.flush()
            }
        }
    }

    private fun postSnapshotToPeer(host: String, port: Int, snap: AccountSyncSnapshot): AccountSyncSnapshot? {
        return runCatching {
            val payload = gson.toJson(snap).toByteArray(Charsets.UTF_8)
            Socket(InetAddress.getByName(host), port).use { sock ->
                sock.soTimeout = 7000
                val out = BufferedOutputStream(sock.getOutputStream())
                val hdr = "POST /sync HTTP/1.1\r\nHost: $host:$port\r\nContent-Type: application/json\r\nContent-Length: ${payload.size}\r\nConnection: close\r\n\r\n"
                out.write(hdr.toByteArray(Charsets.UTF_8))
                out.write(payload)
                out.flush()
                sock.shutdownOutput()

                val respStr = sock.getInputStream().readBytes().toString(Charsets.UTF_8)
                val bodyIdx = respStr.indexOf("\r\n\r\n")
                val json = if (bodyIdx >= 0) respStr.substring(bodyIdx + 4).trim() else respStr.trim()
                gson.fromJson(json, AccountSyncSnapshot::class.java)
            }
        }.getOrNull()
    }

    private fun registerNsdService(accountHash: String, port: Int) {
        val mgr = nsdManager ?: return
        val svcName = "fh_sync_${accountHash.take(10)}_${port}"
        registeredServiceName = svcName
        val info = NsdServiceInfo().apply {
            serviceName = svcName
            serviceType = "_fhmultimediasync._tcp."
            setPort(port)
        }
        val listener = object : NsdManager.RegistrationListener {
            override fun onServiceRegistered(serviceInfo: NsdServiceInfo) {
                registeredServiceName = serviceInfo.serviceName
            }
            override fun onRegistrationFailed(serviceInfo: NsdServiceInfo, errorCode: Int) {}
            override fun onServiceUnregistered(serviceInfo: NsdServiceInfo) {}
            override fun onUnregistrationFailed(serviceInfo: NsdServiceInfo, errorCode: Int) {}
        }
        registrationListener = listener
        runCatching { mgr.registerService(info, NsdManager.PROTOCOL_DNS_SD, listener) }
    }

    private fun startNsdDiscovery(accountHash: String) {
        val mgr = nsdManager ?: return
        val expectedPrefix = "fh_sync_${accountHash.take(10)}_"
        val listener = object : NsdManager.DiscoveryListener {
            override fun onDiscoveryStarted(regType: String) {}
            override fun onServiceFound(service: NsdServiceInfo) {
                val name = service.serviceName.orEmpty()
                if (name == registeredServiceName || !name.startsWith(expectedPrefix)) return
                @Suppress("DEPRECATION")
                mgr.resolveService(service, object : NsdManager.ResolveListener {
                    override fun onResolveFailed(serviceInfo: NsdServiceInfo, errorCode: Int) {}
                    override fun onServiceResolved(resolved: NsdServiceInfo) {
                        @Suppress("DEPRECATION")
                        val host = resolved.host?.hostAddress ?: return
                        val port = resolved.port
                        if (port > 0) {
                            discoveredPeers[resolved.serviceName] = host to port
                            _state.value = _state.value.copy(discoveredPeersCount = discoveredPeers.size)
                            scope.launch { syncNow(silent = true) }
                        }
                    }
                })
            }
            override fun onServiceLost(service: NsdServiceInfo) {
                discoveredPeers.remove(service.serviceName)
                _state.value = _state.value.copy(discoveredPeersCount = discoveredPeers.size)
            }
            override fun onDiscoveryStopped(serviceType: String) {}
            override fun onStartDiscoveryFailed(serviceType: String, errorCode: Int) {}
            override fun onStopDiscoveryFailed(serviceType: String, errorCode: Int) {}
        }
        discoveryListener = listener
        runCatching { mgr.discoverServices("_fhmultimediasync._tcp.", NsdManager.PROTOCOL_DNS_SD, listener) }
    }

    private fun stopPeerSyncService() {
        val mgr = nsdManager
        discoveryListener?.let { l -> runCatching { mgr?.stopServiceDiscovery(l) } }
        registrationListener?.let { l -> runCatching { mgr?.unregisterService(l) } }
        discoveryListener = null
        registrationListener = null
        discoveredPeers.clear()
        runCatching { serverSocket?.close() }
        serverSocket = null
        serverJob?.cancel()
        serverJob = null
    }

    private fun resolveCloudEndpoint(rawUrl: String, accountHash: String): String? {
        val clean = rawUrl.trim().trimEnd('/')
        if (!clean.startsWith("http://") && !clean.startsWith("https://")) return null
        return if (clean.contains("firebaseio.com")) {
            "$clean/fh_sync/$accountHash.json"
        } else {
            "$clean/$accountHash"
        }
    }

    private fun fetchCloudSnapshot(url: String): AccountSyncSnapshot? {
        return runCatching {
            val req = Request.Builder().url(url).get().build()
            syncClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use null
                val body = resp.body?.string()?.trim() ?: return@use null
                if (body == "null" || body.isBlank()) return@use null
                gson.fromJson(body, AccountSyncSnapshot::class.java)
            }
        }.getOrNull()
    }

    private fun putCloudSnapshot(url: String, snap: AccountSyncSnapshot): Boolean {
        return runCatching {
            val req = Request.Builder()
                .url(url)
                .put(gson.toJson(snap).toRequestBody(jsonMediaType))
                .build()
            syncClient.newCall(req).execute().use { it.isSuccessful }
        }.getOrDefault(false)
    }

    private fun sha256Hex(raw: String): String {
        val bytes = MessageDigest.getInstance("SHA-256").digest(raw.toByteArray(Charsets.UTF_8))
        return bytes.joinToString("") { "%02x".format(it) }
    }

    fun destroy() {
        stopPeerSyncService()
    }
}
