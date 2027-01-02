package com.fh.multimedia

import android.app.Application
import android.util.Log
import coil.ImageLoader
import coil.disk.DiskCache
import coil.memory.MemoryCache
import com.fh.multimedia.ai.ComicOcrEngine
import com.fh.multimedia.ai.ComicTtsManager
import com.fh.multimedia.ai.LlmNarrativeEngine
import com.fh.multimedia.ai.LocalHermesAiEngine
import com.fh.multimedia.data.local.AppPreferencesRepository
import com.fh.multimedia.data.model.DnsMode
import com.fh.multimedia.data.remote.AdBlocker
import com.fh.multimedia.data.remote.ExternalCatalogSources
import com.fh.multimedia.data.remote.ForumScraper
import com.fh.multimedia.data.remote.KaizenComicSource
import com.fh.multimedia.data.remote.KomikuSource
import com.fh.multimedia.data.remote.MangaDexApi
import com.fh.multimedia.data.remote.MangaPillSource
import com.fh.multimedia.data.remote.NovelLibrarySource
import com.fh.multimedia.data.remote.SankaComicSources
import com.fh.multimedia.data.remote.ShinigamiSource
import com.fh.multimedia.data.remote.TranslateService
import com.fh.multimedia.data.remote.VideoLibrarySource
import com.fh.multimedia.data.remote.WeebCentralSource
import com.fh.multimedia.data.repository.ComicRepository
import com.fh.multimedia.data.source.RemoteSourceRegistryClient
import com.fh.multimedia.data.sync.AccountCloudSyncManager
import com.fh.multimedia.data.update.GitHubOtaUpdater
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import okhttp3.Dns
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import okhttp3.dnsoverhttps.DnsOverHttps
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import java.net.InetAddress
import java.net.UnknownHostException
import java.util.concurrent.TimeUnit

/**
 * Application root container for FH Multimedia.
 *
 * Manages Encrypted DNS (DoH), AdBlocker network filtering, memory-bounded Coil caching,
 * multi-source repositories, OCR/Translation/TTS engines, Hermes AI, and Google Account sync.
 */
class FhMultimediaApp : Application() {

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    @Volatile
    private var currentDnsMode: DnsMode = DnsMode.ADGUARD_DOH

    lateinit var okHttpClient: OkHttpClient
        private set

    lateinit var imageLoader: ImageLoader
        private set

    lateinit var preferencesRepository: AppPreferencesRepository
        private set

    lateinit var comicRepository: ComicRepository
        private set

    lateinit var videoLibrarySource: VideoLibrarySource
        private set

    lateinit var novelLibrarySource: NovelLibrarySource
        private set

    lateinit var translateService: TranslateService
        private set

    lateinit var ocrEngine: ComicOcrEngine
        private set

    lateinit var ttsManager: ComicTtsManager
        private set

    lateinit var llmNarrativeEngine: LlmNarrativeEngine
        private set

    lateinit var localHermesAiEngine: LocalHermesAiEngine
        private set

    lateinit var accountSyncManager: AccountCloudSyncManager
        private set

    lateinit var otaUpdater: GitHubOtaUpdater
        private set

    lateinit var remoteSourceRegistry: RemoteSourceRegistryClient
        private set

    override fun onCreate() {
        super.onCreate()

        preferencesRepository = AppPreferencesRepository(this)
        observePreferences()

        okHttpClient = buildProtectedOkHttpClient()
        imageLoader = buildMemoryBoundedImageLoader(okHttpClient)

        val retrofit = Retrofit.Builder()
            .baseUrl("https://api.mangadex.org/")
            .client(okHttpClient)
            .addConverterFactory(GsonConverterFactory.create())
            .build()

        val mangaDexApi = retrofit.create(MangaDexApi::class.java)
        translateService = TranslateService(okHttpClient)
        videoLibrarySource = VideoLibrarySource(okHttpClient)
        novelLibrarySource = NovelLibrarySource(okHttpClient)

        comicRepository = ComicRepository(
            api = mangaDexApi,
            komikuSource = KomikuSource(okHttpClient),
            sankaComicSources = SankaComicSources(okHttpClient),
            shinigamiSource = ShinigamiSource(okHttpClient),
            weebCentralSource = WeebCentralSource(okHttpClient),
            mangaPillSource = MangaPillSource(okHttpClient),
            kaizenComicSource = KaizenComicSource(okHttpClient),
            externalSources = ExternalCatalogSources(okHttpClient),
            translateService = translateService,
            forumScraper = ForumScraper(okHttpClient)
        )

        ocrEngine = ComicOcrEngine(this, imageLoader, okHttpClient)
        ttsManager = ComicTtsManager(this, okHttpClient)
        localHermesAiEngine = LocalHermesAiEngine(this)
        llmNarrativeEngine = LlmNarrativeEngine(okHttpClient, localHermesAiEngine)
        accountSyncManager = AccountCloudSyncManager(
            context = this,
            prefsRepository = preferencesRepository,
            okHttpClient = okHttpClient
        )
        otaUpdater = GitHubOtaUpdater(
            context = this,
            okHttpClient = okHttpClient
        )
        remoteSourceRegistry = RemoteSourceRegistryClient(okHttpClient)
        videoLibrarySource.bindDynamicMirrorProvider { remoteSourceRegistry.getLiveMirrors(it) }
        appScope.launch {
            remoteSourceRegistry.refresh()
        }

        appScope.launch {
            preferencesRepository.preferencesFlow.collect { prefs ->
                ttsManager.updatePreferences(prefs)
            }
        }
        appScope.launch {
            val prefs = runCatching { preferencesRepository.preferencesFlow.first() }.getOrNull()
            if (prefs?.isHermesEnabled() != false) {
                runCatching { ocrEngine.prewarmEngines() }
            } else {
                localHermesAiEngine.setHermesEnabled(false)
            }
        }
    }

    private fun observePreferences() {
        appScope.launch {
            preferencesRepository.preferencesFlow.collect { prefs ->
                currentDnsMode = prefs.dnsMode
                if (::localHermesAiEngine.isInitialized) {
                    val enabled = prefs.isHermesEnabled()
                    if (enabled != localHermesAiEngine.state.value.isHermesEnabled) {
                        localHermesAiEngine.setHermesEnabled(enabled)
                    }
                    if (!prefs.isHermesAutonomousEnabled() && localHermesAiEngine.state.value.isAutonomousAgentActive) {
                        localHermesAiEngine.setAutonomousAgentActive(false)
                    }
                }
                if (::accountSyncManager.isInitialized) {
                    accountSyncManager.onPreferencesUpdated(
                        email = prefs.googleAccountEmail,
                        displayName = prefs.googleAccountName,
                        cloudUrl = prefs.cloudSyncUrl,
                        autoSync = prefs.isAutoCloudSyncEnabled(),
                        lastSynced = prefs.lastSyncedAtMillis
                    )
                }
            }
        }
    }

    private fun buildProtectedOkHttpClient(): OkHttpClient {
        val bootstrapClient = OkHttpClient.Builder()
            .connectTimeout(4, TimeUnit.SECONDS)
            .readTimeout(4, TimeUnit.SECONDS)
            .callTimeout(5, TimeUnit.SECONDS)
            .build()

        val cloudflareDoh = DnsOverHttps.Builder()
            .client(bootstrapClient)
            .url("https://cloudflare-dns.com/dns-query".toHttpUrl())
            .bootstrapDnsHosts(
                InetAddress.getByName("1.1.1.1"),
                InetAddress.getByName("1.0.0.1")
            )
            .includeIPv6(false)
            .build()

        val googleDoh = DnsOverHttps.Builder()
            .client(bootstrapClient)
            .url("https://dns.google/dns-query".toHttpUrl())
            .bootstrapDnsHosts(
                InetAddress.getByName("8.8.8.8"),
                InetAddress.getByName("8.8.4.4")
            )
            .includeIPv6(false)
            .build()

        val adguardDoh = DnsOverHttps.Builder()
            .client(bootstrapClient)
            .url("https://dns.adguard-dns.com/dns-query".toHttpUrl())
            .bootstrapDnsHosts(
                InetAddress.getByName("94.140.14.14"),
                InetAddress.getByName("94.140.15.15")
            )
            .includeIPv6(false)
            .build()

        fun isUsableIp(addr: InetAddress): Boolean =
            !addr.isAnyLocalAddress && !addr.isLoopbackAddress && !addr.isMulticastAddress

        val smartDns = object : Dns {
            override fun lookup(hostname: String): List<InetAddress> {
                if (currentDnsMode == DnsMode.ADGUARD_DOH && AdBlocker.isStrictAdHost(hostname)) {
                    throw UnknownHostException("Blocked ad host: $hostname")
                }

                val forceSafeDoh = AdBlocker.isWhitelistedMediaHost(hostname)
                val primary = when {
                    currentDnsMode == DnsMode.SYSTEM -> return Dns.SYSTEM.lookup(hostname)
                    forceSafeDoh && currentDnsMode == DnsMode.ADGUARD_DOH -> cloudflareDoh
                    currentDnsMode == DnsMode.ADGUARD_DOH -> adguardDoh
                    currentDnsMode == DnsMode.CLOUDFLARE_DOH -> cloudflareDoh
                    else -> googleDoh
                }
                val secondary = when {
                    primary === adguardDoh -> cloudflareDoh
                    primary === cloudflareDoh -> googleDoh
                    else -> cloudflareDoh
                }

                runCatching { primary.lookup(hostname) }
                    .getOrNull()
                    ?.filter(::isUsableIp)
                    ?.takeIf { it.isNotEmpty() }
                    ?.let { return it }

                runCatching { secondary.lookup(hostname) }
                    .getOrNull()
                    ?.filter(::isUsableIp)
                    ?.takeIf { it.isNotEmpty() }
                    ?.let { return it }

                return try {
                    Dns.SYSTEM.lookup(hostname)
                        .filter(::isUsableIp)
                        .ifEmpty { throw UnknownHostException("No routable IP for $hostname") }
                } catch (e: UnknownHostException) {
                    Log.w("FhNet", "DNS lookup failed for $hostname: ${e.message}")
                    throw e
                }
            }
        }

        return OkHttpClient.Builder()
            .dns(smartDns)
            .connectTimeout(14, TimeUnit.SECONDS)
            .readTimeout(24, TimeUnit.SECONDS)
            .addInterceptor { chain ->
                val original = chain.request()
                val rawUrl = original.url.toString()
                if (AdBlocker.isAdRequest(rawUrl)) {
                    return@addInterceptor Response.Builder()
                        .request(original)
                        .protocol(Protocol.HTTP_1_1)
                        .code(403)
                        .message("Blocked by FH AdGuard Shield")
                        .body(ByteArray(0).toResponseBody(null))
                        .build()
                }
                val host = original.url.host.lowercase()
                val builder = original.newBuilder()
                applySourceHeaders(builder, host, original.url.scheme, original.url.host)
                chain.proceed(builder.build())
            }
            .build()
    }

    private fun applySourceHeaders(
        builder: okhttp3.Request.Builder,
        host: String,
        scheme: String,
        rawHost: String
    ) {
        val mobileUa = "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 Chrome/126.0.0.0 Mobile Safari/537.36"
        val desktopUa = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 Chrome/131.0.0.0 Safari/537.36"
        when {
            host.contains("komiku") ->
                builder.header("User-Agent", mobileUa).header("Referer", "https://komiku.org/")
            host.contains("bacakomik") || host.contains("komikindo") || host.contains("sankavollerei") || host.contains("amatipolanya") ->
                builder.header("User-Agent", mobileUa).header("Referer", "https://komikindo.ch/")
            host.contains("weebcentral") || host.contains("planeptune") || host.contains("temp.compsci") ->
                builder.header("User-Agent", mobileUa).header("Referer", "https://weebcentral.com/")
            host.contains("mangapill") || host.contains("readdetectiveconan") ->
                builder.header("User-Agent", mobileUa).header("Referer", "https://mangapill.com/")
            host.contains("anime-indo") || host.contains("xtwap") || host.contains("btube") ->
                builder.header("User-Agent", desktopUa).header("Referer", "https://anime-indo.lol/")
            host.contains("animasuid") ->
                builder.header("User-Agent", desktopUa).header("Referer", "https://animasuid.com/")
            host.contains("layar.asia") ->
                builder.header("User-Agent", desktopUa).header("Referer", "https://server-1.layar.asia/")
            host.contains("donghuaworld") ->
                builder.header("User-Agent", desktopUa).header("Referer", "https://donghuaworld.com/")
            host.contains("byse") || host.contains("upns") || host.contains("strp2p") || host.contains("p2pstream") ->
                builder.header("User-Agent", desktopUa).header("Referer", "$scheme://$rawHost/")
            host.contains("abyss") || host.contains("sssrr") || host.contains("hydrax") ->
                builder.header("User-Agent", desktopUa).header("Referer", "https://abyssplayer.com/")
            host.contains("morencius") || host.contains("dramabox") ->
                builder.header("User-Agent", desktopUa).header("Referer", "$scheme://$rawHost/")
            host.contains("webdracin") || host.contains("inicdn") ->
                builder.header("User-Agent", desktopUa).header("Referer", "https://webdracin.com/")
            host.contains("reelshort") || host.contains("crazymaplestudios") ->
                builder.header("User-Agent", desktopUa)
                    .header("Referer", "https://www.reelshort.com/")
            host.contains("otakudesu") ->
                builder.header("User-Agent", desktopUa).header("Referer", "https://otakudesu.show/")
            host.contains("samehadaku") ->
                builder.header("User-Agent", desktopUa).header("Referer", "https://samehadaku.casa/")
            host.contains("shinigami") ->
                builder.header("User-Agent", desktopUa)
                    .header("Origin", "https://s2.shinigami.mx")
                    .header("Referer", "https://s2.shinigami.mx/")
            host.contains("dailymotion") ->
                builder.header("User-Agent", desktopUa).header("Referer", "https://www.dailymotion.com/")
            host.contains("novelringan") ->
                builder.header("User-Agent", desktopUa).header("Referer", "https://novelringan.com/")
            host.contains("nontondrama") ->
                builder.header("User-Agent", desktopUa).header("Referer", "https://tv1.nontondrama.vip/")
            host.contains("lk21official") || host.contains("gudangvape") || host.contains("assetsy.de") ->
                builder.header("User-Agent", desktopUa).header("Referer", "https://tv14.lk21official.cc/")
            host.contains("videonode") ->
                builder.header("User-Agent", desktopUa)
                    .header("Origin", "https://videonode.de")
                    .header("Referer", "https://videonode.de/")
            host.contains("cutad.web.id") ->
                builder.header("User-Agent", desktopUa).header("Referer", "https://www.cutad.web.id/")
            host.contains("drakorid.bar") ->
                builder.header("User-Agent", desktopUa).header("Referer", "https://drakorid.bar/")
            host.contains("nontondramachina.me") ->
                builder.header("User-Agent", desktopUa).header("Referer", "https://www.nontondramachina.me/")
            host.contains("youtube-anime.com") || host.contains("allmanga") ->
                builder.header("User-Agent", desktopUa).header("Referer", "https://allmanga.to/")
                    .header("Origin", "https://www.reelshort.com")
            host.contains("anichin.moe") ->
                builder.header("User-Agent", desktopUa).header("Referer", "https://anichin.moe/")
            host.contains("anichin") ->
                builder.header("User-Agent", desktopUa).header("Referer", "https://anichin.com.co/")
            host.contains("animexin") ->
                builder.header("User-Agent", desktopUa).header("Referer", "https://animexin.dev/")
            host.contains("dailymotion") ->
                builder.header("User-Agent", desktopUa).header("Referer", "https://geo.dailymotion.com/")
            host.contains("sektenovel") || host.contains("novelringan") || host.contains("wp.com") ->
                builder.header("User-Agent", desktopUa).header(
                    "Referer",
                    if (host.contains("sektenovel")) "https://sektenovel.id/" else "https://novelringan.com/"
                )
            else -> builder.header("User-Agent", "FHMultimedia/1.0 (Android; Jetpack Compose)")
        }
    }

    private fun buildMemoryBoundedImageLoader(client: OkHttpClient): ImageLoader =
        ImageLoader.Builder(this)
            .okHttpClient(client)
            .allowRgb565(true)
            .respectCacheHeaders(false)
            .memoryCache {
                MemoryCache.Builder(this)
                    .maxSizePercent(0.14)
                    .build()
            }
            .diskCache {
                DiskCache.Builder()
                    .directory(cacheDir.resolve("fh_media_image_cache"))
                    .maxSizePercent(0.05)
                    .build()
            }
            .crossfade(120)
            .build()
}
