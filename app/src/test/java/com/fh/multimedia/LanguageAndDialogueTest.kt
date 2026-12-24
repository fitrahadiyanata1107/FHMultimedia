package com.fh.multimedia

import com.fh.multimedia.ai.ComicSfxEngine
import com.fh.multimedia.ai.LanguageDetector
import com.fh.multimedia.data.model.DnsMode
import com.fh.multimedia.data.model.UserPreferences
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * Unit tests verifying script detection, SFX classification, and default [UserPreferences].
 */
class LanguageAndDialogueTest {

    @Test
    fun `given japanese and korean scripts, when detected, then returns expected language codes`() {
        assertEquals("ja", LanguageDetector.detectScriptLanguage("これはテストです"))
        assertEquals("ko", LanguageDetector.detectScriptLanguage("안녕하세요 테스트입니다"))
        assertEquals("zh", LanguageDetector.detectScriptLanguage("这是中文测试"))
        assertNull(LanguageDetector.detectScriptLanguage("Halo dunia ini bahasa Indonesia"))
    }

    @Test
    fun `given comic sfx strings, when classified, then returns matching categories`() {
        val boom = ComicSfxEngine.classifySfx("BOOM!!")
        val slash = ComicSfxEngine.classifySfx("SLASH!")
        assertNotNull(boom)
        assertEquals(ComicSfxEngine.SfxCategory.IMPACT, boom?.category)
        assertNotNull(slash)
        assertEquals(ComicSfxEngine.SfxCategory.SLASH, slash?.category)
    }

    @Test
    fun `given default preferences, when instantiated, then uses 1_35x tts rate and adguard doh`() {
        val prefs = UserPreferences()
        assertEquals(1.35f, prefs.ttsRate, 0.001f)
        assertEquals(DnsMode.ADGUARD_DOH, prefs.dnsMode)
        assertEquals(true, prefs.isHermesEnabled())
    }
}
