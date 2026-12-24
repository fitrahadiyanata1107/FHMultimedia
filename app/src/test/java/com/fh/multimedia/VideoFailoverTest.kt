package com.fh.multimedia

import com.fh.multimedia.data.model.VideoSourceType
import com.fh.multimedia.data.remote.AdBlocker
import com.fh.multimedia.data.remote.ExtendedVideoSources
import kotlinx.coroutines.test.runTest
import okhttp3.OkHttpClient
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Unit tests verifying video mirror list generation and player host allowlisting.
 */
class VideoFailoverTest {

    @Test
    fun `given tmdb movie episode id, when fetching servers, then returns multiple valid mirrors`() = runTest {
        val sources = ExtendedVideoSources(OkHttpClient())
        val servers = sources.fetchEpisodeServers("tmdbplay:movie:533535:0:0", VideoSourceType.MOVIES_HD)
        assertTrue(servers.size >= 7)
        assertTrue(servers.any { it.url.contains("vidlink.pro") })
        assertTrue(servers.any { it.url.contains("vidsrc") })
    }

    @Test
    fun `given new embed player hosts, when checked by AdBlocker, then allowed as player hosts`() {
        assertTrue(AdBlocker.isSameOrAllowedPlayerHost("https://sametv.online/embed/abc", "https://sametv.online/embed/abc"))
        assertTrue(AdBlocker.isSameOrAllowedPlayerHost("https://rumble.com/embed/v123", "https://rumble.com/embed/v123"))
        assertTrue(AdBlocker.isSameOrAllowedPlayerHost("https://filedon.co/embed/xyz", "https://filedon.co/embed/xyz"))
        assertFalse(AdBlocker.isAdRequest("https://cdn.odcloud.net/anime/ep1.mp4"))
    }
}
