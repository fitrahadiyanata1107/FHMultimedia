package com.fh.multimedia.data.source

import com.fh.multimedia.data.model.VideoSourceType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

/**
 * Dynamically reads live source mirrors and open-source IPTV playlists from
 * `sources_registry.json` on GitHub so new live mirrors/playlists take effect
 * without requiring a full APK rebuild.
 */
class RemoteSourceRegistryClient(
    private val okHttpClient: OkHttpClient
) {
    companion object {
        const val REGISTRY_URL =
            "https://raw.githubusercontent.com/fitrahadiyanata1107/FHMultimedia/main/sources_registry.json"
    }

    private val mirrorMap = ConcurrentHashMap<String, List<String>>()

    private val _iptvPlaylists = MutableStateFlow<List<Pair<String, String>>>(emptyList())
    val iptvPlaylists: StateFlow<List<Pair<String, String>>> = _iptvPlaylists.asStateFlow()

    /**
     * Fetches the latest registry JSON safely in the background.
     * Silently retains built-in defaults if offline or if the file has not yet been published.
     */
    suspend fun refresh(): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            val req = Request.Builder()
                .url(REGISTRY_URL)
                .header("Accept", "application/json")
                .header("User-Agent", "FHMultimedia-RegistryClient/1.0")
                .build()
            okHttpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@runCatching false
                val body = resp.body?.string().orEmpty()
                if (body.isBlank()) return@runCatching false
                parseRegistryJson(body)
                true
            }
        }.getOrDefault(false)
    }

    internal fun parseRegistryJson(rawJson: String) {
        val root = JSONObject(rawJson)
        val integrated = root.optJSONArray("integrated") ?: return
        val newIptv = mutableListOf<Pair<String, String>>()

        for (i in 0 until integrated.length()) {
            val entry = integrated.optJSONObject(i) ?: continue
            val id = entry.optString("id").trim().lowercase(Locale.ROOT)
            val category = entry.optString("category").trim().lowercase(Locale.ROOT)
            val name = entry.optString("name").trim()
            val primary = entry.optJSONObject("primary")
            val primaryUrl = primary?.optString("url")?.trim().orEmpty()
            val primaryLive = primary?.optBoolean("live", false) ?: false

            if (category == "iptv" && primaryLive && primaryUrl.startsWith("http")) {
                val label = name.removePrefix("IPTV ").ifBlank { id }
                newIptv.add(label to primaryUrl)
            }

            val mirrorsArr = entry.optJSONArray("mirrors")
            if (mirrorsArr != null && mirrorsArr.length() > 0) {
                val liveUrls = buildList {
                    for (m in 0 until mirrorsArr.length()) {
                        val mObj = mirrorsArr.optJSONObject(m) ?: continue
                        val mUrl = mObj.optString("url").trim().trimEnd('/')
                        if (mObj.optBoolean("live", false) && mUrl.startsWith("http")) {
                            add(mUrl)
                        }
                    }
                }
                if (liveUrls.isNotEmpty()) {
                    mirrorMap[id] = liveUrls
                }
            }
        }

        if (newIptv.isNotEmpty()) {
            _iptvPlaylists.value = newIptv
        }
    }

    /**
     * Returns dynamic live mirrors for [source], if any were published in the registry.
     */
    fun getLiveMirrors(source: VideoSourceType): List<String> =
        mirrorMap[source.name.lowercase(Locale.ROOT)].orEmpty()
}
