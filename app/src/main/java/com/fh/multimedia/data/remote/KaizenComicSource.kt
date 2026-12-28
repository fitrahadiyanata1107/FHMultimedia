package com.fh.multimedia.data.remote

import android.util.Log
import com.fh.multimedia.data.model.Chapter
import com.fh.multimedia.data.model.ChapterPages
import com.fh.multimedia.data.model.Comic
import com.fh.multimedia.data.model.ComicSourceType
import com.fh.multimedia.data.model.TagGroup
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import java.util.concurrent.ConcurrentHashMap

/**
 * Manga source from serene-brew/kaizen-app (hellscape & heavenscape APIs).
 * Provides multiple categories (Popular, Action & Fantasy, Romance & Drama) plus direct page reading.
 */
class KaizenComicSource(
    private val okHttpClient: OkHttpClient
) {
    companion object {
        private const val TAG = "AIComicKaizen"
        private const val API_BASE = "https://hellscape.vercel.app/api"
        private const val SEARCH_BASE = "https://heavenscape.vercel.app/api"
        private const val REF_URL = "https://heavenscape.vercel.app/reference.json"
        private const val UA = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 Chrome/131.0.0.0 Safari/537.36"

        fun isKaizenComicId(id: String): Boolean = id.startsWith("kaizen::")
        fun isKaizenChapterId(id: String): Boolean = id.startsWith("kaizen_ch::")
    }

    @Volatile
    private var cachedReferer: String = "https://allmanga.to"
    private val cache = ConcurrentHashMap<String, Comic>()

    private fun resolveReferer(): String {
        runCatching {
            val req = Request.Builder().url(REF_URL).header("User-Agent", UA).build()
            okHttpClient.newCall(req).execute().use { resp ->
                if (resp.isSuccessful) {
                    val obj = JSONObject(resp.body?.string().orEmpty())
                    val r = obj.optString("referer").ifBlank { obj.optString("referrer") }.trim()
                    if (r.startsWith("http")) cachedReferer = r
                }
            }
        }
        return cachedReferer
    }

    private fun getJson(url: String): JSONObject? {
        val ref = cachedReferer.ifBlank { resolveReferer() }
        val req = Request.Builder()
            .url(url)
            .header("User-Agent", UA)
            .header("Referer", ref)
            .build()
        okHttpClient.newCall(req).execute().use { resp ->
            if (resp.code == 403 || resp.code == 401) {
                val freshRef = resolveReferer()
                val retry = Request.Builder().url(url).header("User-Agent", UA).header("Referer", freshRef).build()
                okHttpClient.newCall(retry).execute().use { r2 ->
                    if (!r2.isSuccessful) return null
                    return JSONObject(r2.body?.string().orEmpty())
                }
            }
            if (!resp.isSuccessful) return null
            return JSONObject(resp.body?.string().orEmpty())
        }
    }

    suspend fun fetchPopular(): Result<List<Comic>> = withContext(Dispatchers.IO) {
        runCatching {
            val json = getJson("$API_BASE/manga/popular") ?: return@runCatching emptyList()
            parseMangaList(json.optJSONArray("result"), "Popular")
        }
    }

    suspend fun fetchByCategory(genresCsv: String): Result<List<Comic>> = withContext(Dispatchers.IO) {
        runCatching {
            val enc = URLEncoder.encode(genresCsv, "UTF-8").replace("+", "%20")
            val json = getJson("$SEARCH_BASE/manga/filters/$enc") ?: return@runCatching emptyList()
            parseMangaList(json.optJSONArray("result"), genresCsv)
        }
    }

    suspend fun search(query: String): Result<List<Comic>> = withContext(Dispatchers.IO) {
        runCatching {
            val clean = query.trim()
            if (clean.isEmpty()) return@runCatching fetchPopular().getOrDefault(emptyList())
            val enc = URLEncoder.encode(clean, "UTF-8").replace("+", "%20")
            val json = getJson("$SEARCH_BASE/manga/search/$enc") ?: return@runCatching emptyList()
            parseMangaList(json.optJSONArray("result"), "Search")
        }
    }

    suspend fun fetchDetailAndChapters(comicId: String): Result<Pair<Comic, List<Chapter>>> =
        withContext(Dispatchers.IO) {
            runCatching {
                val rawId = comicId.removePrefix("kaizen::").trim()
                val detailObj = getJson("$SEARCH_BASE/manga/id/$rawId")?.optJSONObject("result")
                val cached = cache[comicId]
                val title = detailObj?.optString("name").orEmpty()
                    .ifBlank { detailObj?.optString("title").orEmpty() }
                    .ifBlank { detailObj?.optString("englishName").orEmpty() }
                    .ifBlank { cached?.title ?: "Kaizen Manga" }
                val cover = fixThumb(
                    detailObj?.optString("thumbnail").orEmpty().ifBlank { cached?.coverImageUrl.orEmpty() }
                )
                val desc = detailObj?.optString("description").orEmpty()
                    .ifBlank { detailObj?.optString("summary").orEmpty() }
                    .ifBlank { cached?.description ?: "Manga from Kaizen" }

                // Read chapter list via /manga/read/{id}/sub/1 (or sub from chapters JSON)
                val readMeta = runCatching { getJson("$SEARCH_BASE/manga/read/$rawId/sub/1") }.getOrNull()
                    ?: runCatching { getJson("$SEARCH_BASE/manga/read/$rawId/raw/1") }.getOrNull()
                val chObj = readMeta?.optJSONObject("chapters") ?: detailObj?.optJSONObject("chapters")

                val chapters = mutableListOf<Chapter>()
                val subArr = chObj?.optJSONArray("sub") ?: JSONArray()
                val rawArr = chObj?.optJSONArray("raw") ?: JSONArray()
                val useLang = if (subArr.length() > 0) "en" else "ja"
                val useType = if (subArr.length() > 0) "sub" else "raw"
                val targetArr = if (subArr.length() > 0) subArr else rawArr

                if (targetArr.length() > 0) {
                    for (i in 0 until targetArr.length()) {
                        val chNum = targetArr.optString(i).trim()
                        if (chNum.isBlank()) continue
                        chapters += Chapter(
                            id = "kaizen_ch::$rawId::$useType::$chNum",
                            mangaId = comicId,
                            chapter = chNum,
                            title = "Chapter $chNum",
                            translatedLanguage = useLang
                        )
                    }
                } else {
                    val subCount = maxOf(
                        chObj?.optInt("sub", 0) ?: 0,
                        detailObj?.optInt("subCount", 0) ?: 0
                    )
                    val rawCount = maxOf(
                        chObj?.optInt("raw", 0) ?: 0,
                        detailObj?.optInt("rawCount", 0) ?: 0
                    )
                    val total = if (subCount > 0) subCount else rawCount
                    val typeFallback = if (subCount > 0) "sub" else "raw"
                    val langFallback = if (subCount > 0) "en" else "ja"
                    for (n in total downTo 1) {
                        chapters += Chapter(
                            id = "kaizen_ch::$rawId::$typeFallback::$n",
                            mangaId = comicId,
                            chapter = n.toString(),
                            title = "Chapter $n",
                            translatedLanguage = langFallback
                        )
                    }
                }

                val updatedComic = (cached ?: Comic(id = comicId, source = ComicSourceType.KAIZEN, title = title)).copy(
                    title = title,
                    description = desc,
                    coverImageUrl = cover,
                    coverLargeUrl = cover,
                    originalLanguage = if (useType == "sub") "en" else "ja",
                    availableTranslatedLanguages = listOf(useLang)
                )
                cache[comicId] = updatedComic
                Log.i(TAG, "Kaizen detail $rawId -> ${chapters.size} chapters")
                updatedComic to chapters
            }
        }

    suspend fun fetchChapterPages(chapterId: String): Result<ChapterPages> =
        withContext(Dispatchers.IO) {
            runCatching {
                val parts = chapterId.removePrefix("kaizen_ch::").split("::")
                val rawId = parts.getOrNull(0).orEmpty()
                val type = parts.getOrNull(1) ?: "sub"
                val ch = parts.getOrNull(2) ?: "1"
                val json = getJson("$SEARCH_BASE/manga/read/$rawId/$type/$ch")
                    ?: error("Gagal memuat halaman chapter Kaizen")
                val arr = json.optJSONArray("pages") ?: JSONArray()
                val urls = buildList {
                    for (i in 0 until arr.length()) {
                        val u = arr.optString(i).trim()
                        if (u.startsWith("http")) add(u)
                    }
                }
                ChapterPages(chapterId = chapterId, dataUrls = urls, dataSaverUrls = urls)
            }
        }

    private fun parseMangaList(arr: JSONArray?, categoryLabel: String): List<Comic> {
        if (arr == null) return emptyList()
        return buildList {
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val rawId = o.optString("id").ifBlank { o.optString("_id") }.trim().ifBlank { continue }
                val id = "kaizen::$rawId"
                val title = o.optString("englishName").ifBlank { o.optString("title") }.trim().ifBlank { continue }
                val alt = o.optString("title").takeIf { it != title }.orEmpty()
                val thumb = fixThumb(o.optString("thumbnail"))
                val summary = o.optString("summary").ifBlank { "Kaizen Manga • $categoryLabel" }
                val rating = o.optDouble("score", 0.0).takeIf { !it.isNaN() && it > 0.0 }
                val chSub = o.optJSONObject("chapters")?.optInt("sub", 0) ?: 0
                val status = o.optString("status").ifBlank { "Ongoing" }
                val c = Comic(
                    id = id,
                    source = ComicSourceType.KAIZEN,
                    title = title,
                    altTitle = alt,
                    description = summary,
                    contentRating = "safe",
                    status = status,
                    tags = listOf(TagGroup("Category", listOf(categoryLabel))),
                    flatTags = listOf(categoryLabel),
                    coverImageUrl = thumb,
                    coverLargeUrl = thumb,
                    availableTranslatedLanguages = listOf("en"),
                    latestUploadedChapter = if (chSub > 0) chSub.toString() else null,
                    originalLanguage = "ja",
                    averageRating = rating
                )
                cache[id] = c
                add(c)
            }
        }.distinctBy { it.id }
    }

    private fun fixThumb(raw: String): String {
        val u = raw.trim()
        if (u.isBlank()) return ""
        if (u.startsWith("http://") || u.startsWith("https://")) return u
        return "https://aln.youtube-anime.com/${u.trimStart('/')}"
    }
}
