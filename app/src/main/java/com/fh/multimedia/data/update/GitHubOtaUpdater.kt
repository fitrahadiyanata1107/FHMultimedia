package com.fh.multimedia.data.update

import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import com.fh.multimedia.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream

/**
 * Metadata for a release published on GitHub Releases.
 */
data class OtaReleaseInfo(
    val tagName: String,
    val versionName: String,
    val releaseNotes: String,
    val apkDownloadUrl: String,
    val apkFileName: String,
    val apkSizeBytes: Long,
    val htmlUrl: String
)

sealed interface OtaUpdateState {
    data object Idle : OtaUpdateState
    data object Checking : OtaUpdateState
    data class UpToDate(val currentVersion: String) : OtaUpdateState
    data class UpdateAvailable(val release: OtaReleaseInfo) : OtaUpdateState
    data class Downloading(val release: OtaReleaseInfo, val progress: Float) : OtaUpdateState
    data class ReadyToInstall(val release: OtaReleaseInfo, val apkFile: File) : OtaUpdateState
    data class Error(val message: String) : OtaUpdateState
}

/**
 * Lightweight OTA updater connected directly to GitHub Releases (`fitrahadiyanata1107/FHMultimedia`).
 */
class GitHubOtaUpdater(
    private val context: Context,
    private val okHttpClient: OkHttpClient
) {
    companion object {
        const val REPO_OWNER = "fitrahadiyanata1107"
        const val REPO_NAME = "FHMultimedia"
        private const val LATEST_RELEASE_API =
            "https://api.github.com/repos/$REPO_OWNER/$REPO_NAME/releases/latest"

        /**
         * Returns true if [remoteVersion] (e.g. "1.0.2" or "v1.0.2") is strictly newer than [localVersion].
         */
        fun isNewerVersion(remoteVersion: String, localVersion: String): Boolean {
            val remoteParts = normalizeVersionParts(remoteVersion)
            val localParts = normalizeVersionParts(localVersion)
            val maxLen = maxOf(remoteParts.size, localParts.size)
            for (i in 0 until maxLen) {
                val r = remoteParts.getOrElse(i) { 0 }
                val l = localParts.getOrElse(i) { 0 }
                if (r != l) return r > l
            }
            return false
        }

        private fun normalizeVersionParts(raw: String): List<Int> {
            return raw.trim()
                .removePrefix("v")
                .removePrefix("V")
                .substringBefore('-')
                .substringBefore('+')
                .split('.')
                .map { it.filter(Char::isDigit).toIntOrNull() ?: 0 }
        }
    }

    private val _state = MutableStateFlow<OtaUpdateState>(OtaUpdateState.Idle)
    val state: StateFlow<OtaUpdateState> = _state.asStateFlow()

    suspend fun checkForUpdates() {
        _state.value = OtaUpdateState.Checking
        val result = withContext(Dispatchers.IO) {
            runCatching {
                val req = Request.Builder()
                    .url(LATEST_RELEASE_API)
                    .header("Accept", "application/vnd.github+json")
                    .header("User-Agent", "FHMultimedia-OTA/${BuildConfig.VERSION_NAME}")
                    .build()
                okHttpClient.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) {
                        error(
                            if (resp.code == 404) "Belum ada release APK di GitHub."
                            else "Gagal memeriksa update (HTTP ${resp.code})."
                        )
                    }
                    val json = JSONObject(resp.body?.string().orEmpty())
                    val tag = json.optString("tag_name").trim()
                    val cleanVer = tag.removePrefix("v").removePrefix("V").trim()
                    val notes = json.optString("body").trim()
                    val htmlUrl = json.optString("html_url").trim()
                    val assets = json.optJSONArray("assets")
                    var apkUrl = ""
                    var apkName = ""
                    var apkSize = 0L
                    if (assets != null) {
                        for (i in 0 until assets.length()) {
                            val asset = assets.optJSONObject(i) ?: continue
                            val name = asset.optString("name").trim()
                            if (name.endsWith(".apk", ignoreCase = true)) {
                                apkUrl = asset.optString("browser_download_url").trim()
                                apkName = name
                                apkSize = asset.optLong("size", 0L)
                                if (name.contains("release", ignoreCase = true)) break
                            }
                        }
                    }
                    if (apkUrl.isBlank()) {
                        error("Release $tag ditemukan tetapi file APK belum tersedia.")
                    }
                    OtaReleaseInfo(
                        tagName = tag,
                        versionName = cleanVer.ifBlank { tag },
                        releaseNotes = notes,
                        apkDownloadUrl = apkUrl,
                        apkFileName = apkName.ifBlank { "FHMultimedia-$cleanVer.apk" },
                        apkSizeBytes = apkSize,
                        htmlUrl = htmlUrl
                    )
                }
            }
        }

        result.onSuccess { release ->
            if (isNewerVersion(release.versionName, BuildConfig.VERSION_NAME)) {
                _state.value = OtaUpdateState.UpdateAvailable(release)
            } else {
                _state.value = OtaUpdateState.UpToDate(BuildConfig.VERSION_NAME)
            }
        }.onFailure { err ->
            _state.value = OtaUpdateState.Error(err.message ?: "Gagal memeriksa update.")
        }
    }

    suspend fun downloadAndPrepareInstall(release: OtaReleaseInfo) {
        _state.value = OtaUpdateState.Downloading(release, 0f)
        val result = withContext(Dispatchers.IO) {
            runCatching {
                val updatesDir = File(context.cacheDir, "updates").apply { mkdirs() }
                updatesDir.listFiles()?.forEach { old -> if (old.extension == "apk") old.delete() }
                val targetFile = File(updatesDir, release.apkFileName)

                val req = Request.Builder()
                    .url(release.apkDownloadUrl)
                    .header("User-Agent", "FHMultimedia-OTA/${BuildConfig.VERSION_NAME}")
                    .build()

                okHttpClient.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) error("Unduhan gagal (HTTP ${resp.code}).")
                    val body = resp.body ?: error("Respons unduhan kosong.")
                    val total = body.contentLength().takeIf { it > 0L } ?: release.apkSizeBytes
                    var downloaded = 0L
                    body.byteStream().use { input ->
                        FileOutputStream(targetFile).use { output ->
                            val buffer = ByteArray(16 * 1024)
                            while (true) {
                                val read = input.read(buffer)
                                if (read == -1) break
                                output.write(buffer, 0, read)
                                downloaded += read
                                if (total > 0L) {
                                    val ratio = (downloaded.toFloat() / total.toFloat()).coerceIn(0f, 1f)
                                    _state.value = OtaUpdateState.Downloading(release, ratio)
                                }
                            }
                        }
                    }
                }
                if (!targetFile.exists() || targetFile.length() == 0L) {
                    error("File APK hasil unduhan tidak valid.")
                }
                targetFile
            }
        }

        result.onSuccess { file ->
            _state.value = OtaUpdateState.ReadyToInstall(release, file)
            launchInstaller(file)
        }.onFailure { err ->
            _state.value = OtaUpdateState.Error(err.message ?: "Gagal mengunduh APK update.")
        }
    }

    fun launchInstaller(apkFile: File) {
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            apkFile
        )
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }
}
