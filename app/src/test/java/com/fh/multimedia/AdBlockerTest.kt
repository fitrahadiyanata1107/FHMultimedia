package com.fh.multimedia

import com.fh.multimedia.data.remote.AdBlocker
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Unit tests verifying [AdBlocker] blocks ad/tracker requests while preserving video streams and subtitles.
 */
class AdBlockerTest {

    @Test
    fun `given doubleclick ad script, when checked, then blocked`() {
        val blocked = AdBlocker.isAdRequest("https://pagead2.googlesyndication.com/pagead/js/adsbygoogle.js")
        assertTrue(blocked)
    }

    @Test
    fun `given hls manifest and subtitle vtt, when checked, then allowed`() {
        assertFalse(AdBlocker.isAdRequest("https://cdn.example-stream.com/live/master.m3u8?token=abc"))
        assertFalse(AdBlocker.isAdRequest("https://sub.wyzie.ru/subs/episode1.vtt"))
        assertFalse(AdBlocker.isAdRequest("https://cdn.example-stream.com/video/segment_01.ts"))
    }

    @Test
    fun `given whitelisted player host, when checked, then allowed`() {
        assertTrue(AdBlocker.isSameOrAllowedPlayerHost("https://vidlink.pro/embed/movie/123", "https://vidlink.pro/embed/movie/123"))
    }
}
