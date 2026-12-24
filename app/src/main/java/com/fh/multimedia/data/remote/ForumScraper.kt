package com.fh.multimedia.data.remote

import com.fh.multimedia.data.model.ForumActivityItem
import com.fh.multimedia.data.model.ForumComment
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.jsoup.Jsoup

/**
 * Fetches community discussions and latest forum activity from MangaDex Forums.
 */
class ForumScraper(
    private val okHttpClient: OkHttpClient
) {
    suspend fun fetchLatestActivity(): List<ForumActivityItem> = withContext(Dispatchers.IO) {
        runCatching {
            val request = Request.Builder()
                .url("https://forums.mangadex.org/whats-new/latest-activity")
                .header("User-Agent", "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 Chrome/126.0.0.0 Mobile Safari/537.36")
                .header("Accept", "text/html,application/xhtml+xml")
                .build()

            okHttpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return@runCatching emptyList()
                val html = response.body?.string() ?: return@runCatching emptyList()
                val doc = Jsoup.parse(html)
                doc.select(".block-row.block-row--separated").take(12).mapIndexed { index, el ->
                    val user = el.selectFirst(".username")?.text()?.trim().orEmpty().ifEmpty { "Reader" }
                    val titleEl = el.selectFirst(".contentRow-title")
                    val action = titleEl?.text()?.trim().orEmpty().ifEmpty { "Posted in forum" }
                    val href = titleEl?.selectFirst("a[href]")?.attr("href")
                    val fullUrl = href?.let {
                        if (it.startsWith("http")) it else "https://forums.mangadex.org$it"
                    }
                    val snippet = el.selectFirst(".contentRow-snippet")?.text()?.trim().orEmpty()
                    val time = el.selectFirst("time")?.text()?.trim().orEmpty().ifEmpty { "Recently" }
                    ForumActivityItem(
                        id = "activity_$index",
                        username = user,
                        actionTitle = action,
                        snippet = snippet,
                        timestamp = time,
                        threadUrl = fullUrl
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    suspend fun fetchThreadComments(threadId: Int, repliesCount: Int): List<ForumComment> = withContext(Dispatchers.IO) {
        runCatching {
            val page = maxOf(1, kotlin.math.ceil(repliesCount / 20.0).toInt())
            val url = "https://forums.mangadex.org/threads/$threadId/page-$page"
            val request = Request.Builder()
                .url(url)
                .header("User-Agent", "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 Chrome/126.0.0.0 Mobile Safari/537.36")
                .header("Referer", "https://forums.mangadex.org/")
                .build()

            okHttpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return@runCatching emptyList()
                val html = response.body?.string() ?: return@runCatching emptyList()
                val doc = Jsoup.parse(html)
                doc.select("article.message.message--post").take(20).mapIndexed { idx, post ->
                    val username = post.selectFirst(".message-name .username, .message-name a")
                        ?.text()?.trim().orEmpty().ifEmpty { "Anonymous" }
                    val avatarSrc = post.selectFirst(".message-avatar img")?.attr("src")
                    val avatarUrl = avatarSrc?.let {
                        if (it.startsWith("http")) it else "https://forums.mangadex.org$it"
                    }
                    val time = post.selectFirst("time")?.text()?.trim().orEmpty().ifEmpty { "Recently" }
                    val content = post.selectFirst(".message-body .bbWrapper")?.text()?.trim().orEmpty()
                    ForumComment(
                        id = "comment_${threadId}_$idx",
                        username = username,
                        avatarUrl = avatarUrl,
                        timestamp = time,
                        content = content
                    )
                }.filter { it.content.isNotBlank() }
            }
        }.getOrDefault(emptyList())
    }
}
