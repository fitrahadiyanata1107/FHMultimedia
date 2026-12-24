package com.fh.multimedia

import com.fh.multimedia.data.model.VideoSourceType
import com.fh.multimedia.data.model.VideoStreamServer
import com.fh.multimedia.data.remote.AdBlocker
import com.fh.multimedia.data.remote.ExtendedVideoSources
import com.fh.multimedia.data.remote.NewVerifiedVideoSources
import kotlinx.coroutines.test.runTest
import okhttp3.OkHttpClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Unit tests for newly verified video sources (WebDracin, ReelShort, Anichin.com.co).
 */
class NewVerifiedVideoSourcesTest {

    private val client = OkHttpClient()
    private val sources = NewVerifiedVideoSources(client)

    @Test
    fun `given webdracin card html with cover proxy, when parsed, then unwraps real cover and extracts slug`() {
        val html = """
            <html><body>
              <a href="/drama/cinta-beracun-410001">
                <img src="/api/cover?url=https%3A%2F%2Fcdn.example.com%2Fposter.jpg" />
                <div class="line-clamp-2">Cinta Beracun</div>
                <span class="truncate">DramaBox</span>
                <span>EP 80</span>
              </a>
            </body></html>
        """.trimIndent()

        val cards = sources.parseWebDracinCards(html)
        assertEquals(1, cards.size)
        val item = cards.first()
        assertEquals("wd:cinta-beracun-410001", item.id)
        assertEquals(VideoSourceType.WEBDRACIN, item.source)
        assertEquals("Cinta Beracun", item.title)
        assertEquals("https://cdn.example.com/poster.jpg", item.posterUrl)
        assertTrue(item.episodeBadge.contains("DramaBox"))
    }

    @Test
    fun `given webdracin rsc watch html, when parsed, then extracts drama id and episodes cleanly`() {
        val rscPayload = """{"drama":{"id":"melolo:7702658287","title":"Tersesat di Pulau","synopsis":"Kisah seru","platform":"melolo","cover":"/api/cover?url=https%3A%2F%2Fcdn.example.com%2Fc.jpg","episodes":[{"id":"ep1001","number":1},{"id":"ep1002","number":2}]}}"""
            .replace("\"", "\\\"")
        val html = """<html><script>self.__next_f.push([1,"$rscPayload"])</script></html>"""

        val detail = sources.parseWebDracinWatchRsc("wd:tersesat-melolo", "tersesat-melolo", html)
        assertNotNull(detail)
        assertEquals("Tersesat di Pulau", detail?.series?.title)
        assertEquals(2, detail?.episodes?.size)
        assertEquals("wdplay:melolo:7702658287|1|ep1001", detail?.episodes?.first()?.id)
    }

    @Test
    fun `given webdracin non-extension stream url, when resolved, then marks direct ExoPlayer media and preserves subtitles`() = runTest {
        val extended = ExtendedVideoSources(client)
        val server = VideoStreamServer(
            name = "WebDracin Direct",
            quality = "720p",
            url = "https://tobrutmelolo.inicdn.net/api/v1/video/stream?id=7703194012&auth_key=abc",
            serverId = """[{"url":"https://sub.example.com/id.vtt","lang":"id","label":"Indonesia"}]""",
            source = VideoSourceType.WEBDRACIN
        )

        val resolved = extended.resolvePlayableStream(server)
        assertTrue(resolved.isDirectMedia)
        assertEquals(server.url, resolved.playUrl)
        assertEquals(1, resolved.subtitles.size)
        assertEquals("Indonesia", resolved.subtitles.first().label)
    }

    @Test
    fun `given reelshort title, when formatted to slug, then strips punctuation and lowercases`() {
        assertEquals("cintai-aku-gigit-aku", sources.formatReelShortSlugTitle("Cintai aku, gigit aku!"))
        assertEquals("the-billionaire-s-secret", sources.formatReelShortSlugTitle("The Billionaire's Secret"))
    }

    @Test
    fun `given anichin themesia html cards, when parsed, then normalizes episode url and extracts okru stream`() {
        val cardsHtml = """
            <div class="bs"><div class="bsx">
              <a href="https://anichin.com.co/the-dragon-soul-episode-08-subtitle-indonesia/" title="The Dragon Soul Episode 08">
                <img src="https://anichin.com.co/poster.jpg" />
                <div class="epx">Ep 8</div>
                <div class="tt">The Dragon Soul Episode 08 Subtitle Indonesia</div>
              </a>
            </div></div>
        """.trimIndent()

        val list = sources.parseAnichinCoCards(cardsHtml)
        assertEquals(1, list.size)
        assertEquals("ac:https://anichin.com.co/the-dragon-soul/", list.first().id)
        assertEquals(VideoSourceType.ANICHIN_CO, list.first().source)

        val okHtml = """<div data-options="{&quot;hlsManifestUrl&quot;:&quot;https:\/\/ok6-6.vkuser.net\/video.m3u8?cmd=videoPlayerCdn&quot;}"></div>"""
        assertEquals("https://ok6-6.vkuser.net/video.m3u8?cmd=videoPlayerCdn", sources.extractOkRuStreamFromHtml(okHtml))
    }

    @Test
    fun `given newly integrated player and cdn hosts, when checked by AdBlocker, then allowed cleanly`() {
        assertFalse(AdBlocker.isAdRequest("https://tobrutmelolo.inicdn.net/api/v1/video/stream?id=123"))
        assertFalse(AdBlocker.isAdRequest("https://v-mps.crazymaplestudios.com/abc/h264-ordinary-ld.m3u8"))
        assertTrue(AdBlocker.isSameOrAllowedPlayerHost("https://geo.dailymotion.com/player/xhojl.html?video=k1", "https://geo.dailymotion.com/"))
        assertTrue(AdBlocker.isSameOrAllowedPlayerHost("https://ok.ru/videoembed/123", "https://ok.ru/videoembed/123"))
        assertTrue(AdBlocker.isSameOrAllowedPlayerHost("https://webdracin.com/watch/a?ep=1", "https://webdracin.com/"))
    }

    @Test
    fun `given litespeed lazyloaded anichin wrapper and ad trackers, when processed, then unwraps clean player and blocks ads`() {
        val wrapperHtml = """
            <div id="pembed">
              <iframe data-lazyloaded="1" src="about:blank" data-litespeed-src="https://geo.dailymotion.com/player/xhojl.html?video=k1Am5wjqVjpGzcNoc1c"></iframe>
            </div>
        """.trimIndent()
        val unwrapped = sources.extractPlayerIframeFromHtml(wrapperHtml, "https://anichin.com.co/ep-1/v/1/")
        assertNotNull(unwrapped)
        assertTrue(unwrapped!!.startsWith("https://geo.dailymotion.com/player/xhojl.html?video=k1Am5wjqVjpGzcNoc1c"))
        assertTrue(unwrapped.contains("ads=0"))

        val okDirectHtml = """<div data-options="{&quot;videos&quot;:[{&quot;url&quot;:&quot;https:\/\/ok6-6.vkuser.net\/?expires=179&amp;ct=0&amp;id=123&quot;}]}"></div>"""
        assertTrue(sources.extractOkRuStreamFromHtml(okDirectHtml)?.contains("vkuser.net") == true)

        assertTrue(AdBlocker.isAdRequest("https://imasdk.googleapis.com/js/sdkloader/ima3.js", "https://geo.dailymotion.com/"))
        assertTrue(AdBlocker.isAdRequest("https://dmxleo.dailymotion.com/cdn/vast.xml", "https://geo.dailymotion.com/"))
        assertTrue(AdBlocker.isAdRequest("https://pebed.dm-event.net/track", "https://geo.dailymotion.com/"))
        assertTrue(AdBlocker.isAdRequest("https://xr.chapelsspecif.com/rFs7toKDbfoi6Y31o/150074", "https://anichin.com.co/"))
        assertFalse(AdBlocker.isSameOrAllowedPlayerHost("https://genjotin.site/video/promo", "https://geo.dailymotion.com/player/xhojl.html"))
    }
}
