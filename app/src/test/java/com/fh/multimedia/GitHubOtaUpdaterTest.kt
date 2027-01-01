package com.fh.multimedia

import com.fh.multimedia.data.update.GitHubOtaUpdater
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GitHubOtaUpdaterTest {

    @Test
    fun isNewerVersion_handlesSemanticComparisons() {
        assertTrue(GitHubOtaUpdater.isNewerVersion("v1.0.1", "1.0.0"))
        assertTrue(GitHubOtaUpdater.isNewerVersion("1.1.0", "1.0.9"))
        assertTrue(GitHubOtaUpdater.isNewerVersion("2.0", "1.9.9"))
        assertFalse(GitHubOtaUpdater.isNewerVersion("v1.0.0", "1.0.0"))
        assertFalse(GitHubOtaUpdater.isNewerVersion("1.0.0", "1.0.1"))
        assertFalse(GitHubOtaUpdater.isNewerVersion("0.9.9", "1.0.0"))
    }
}
