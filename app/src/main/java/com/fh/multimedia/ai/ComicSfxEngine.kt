package com.fh.multimedia.ai

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import com.fh.multimedia.data.model.OcrBlockItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.sin
import kotlin.random.Random

/**
 * Sound effect classification & procedural AudioTrack PCM synthesizer inspired by arden-deq/Manga_Voice.
 * Brings comic sound effects and prominent emphasis bubbles alive during Auto Read.
 */
object ComicSfxEngine {

    enum class SfxCategory(val badgeLabel: String) {
        IMPACT("BOOM / IMPACT"),
        CRASH("CRASH"),
        WHOOSH("WHOOSH"),
        SLASH("SLASH"),
        FOOTSTEP("STEP"),
        HEARTBEAT("THUMP"),
        ELECTRIC("ZAP"),
        LIQUID("SPLASH"),
        AMBIENT("RUMBLE"),
        EMPHASIS("EMPHASIS")
    }

    data class SfxMatch(
        val category: SfxCategory,
        val intensity: Float,
        val isPureSfx: Boolean
    )

    private val impactPattern = Regex("쾅|꽝|콰+아*앙+|쿵|쿠궁|탕|펑|퍽|빡|ドド|ゴゴ|ドン|バキ|BO+M|BANG|THUD|DUAR|BRAAK|BLAM|POW|WHAM", RegexOption.IGNORE_CASE)
    private val crashPattern = Regex("와장창|쨍그랑|쿠과광|우르릉|ガシャ|バリ|CRA+SH|CLA+NG|SMASH|SHATTER|KRAK", RegexOption.IGNORE_CASE)
    private val whooshPattern = Regex("휘+이*|휙|후+우+|슈+|쓔+|スッ|シュッ|ヒュ|WHO+SH|SWO+SH|SWISH|WUS+H", RegexOption.IGNORE_CASE)
    private val slashPattern = Regex("촤악|촥|삭|챙|카앙|챡|ザッ|シュパ|SLASH|SHI+NG|SLICE|STAB|SRING", RegexOption.IGNORE_CASE)
    private val footstepPattern = Regex("뚜벅|저벅|타박|또각|쿵쿵|タッ|コツ|STEP|TAP|STOMP|TRAMP", RegexOption.IGNORE_CASE)
    private val heartbeatPattern = Regex("두근|쿵쾅|심쿵|ドキ|THU+MP|DOKI|BA-THUMP|DEG-DEG", RegexOption.IGNORE_CASE)
    private val electricPattern = Regex("지직|찌릿|파직|번쩍|삐익|ビリ|バチ|BZZ+|ZA+P|SPARK|CRACKLE|BZZT", RegexOption.IGNORE_CASE)
    private val liquidPattern = Regex("첨벙|철퍽|찰박|주르륵|뚝뚝|ジャブ|ポタ|SPLASH|DRIP|GLUG|SPLURT|PLOP", RegexOption.IGNORE_CASE)
    private val ambientPattern = Regex("고오오|웅|우우웅|끼익|ゴゴゴ|シーン|RUMBLE|HUM+|CREAK|GROWL|GRR+|ROA+R", RegexOption.IGNORE_CASE)

    fun classifyBlock(block: OcrBlockItem): SfxMatch? {
        val raw = block.originalText.trim()
        val trans = block.translatedText.trim()
        val match = classifySfx(raw) ?: classifySfx(trans)
        if (match != null) {
            val words = raw.split(Regex("\\s+")).filter { it.isNotBlank() }.size
            val pureSfx = !block.isEnclosedBubble && words <= 3
            return match.copy(isPureSfx = pureSfx)
        }

        // Emphasis bubble heuristic from Manga_Voice emphasisBubble.ts:
        // Large dramatic dialogue inside big white bubble or big height ratio (> 5.5% of image)
        if (block.imageHeight > 0) {
            val boxH = block.box.bottom - block.box.top
            val heightRatio = boxH / block.imageHeight.toFloat()
            val hasExclaim = raw.contains("!!") || raw.contains("?!") || trans.contains("!!")
            if (heightRatio >= 0.068f && hasExclaim && raw.length <= 36) {
                return SfxMatch(
                    category = SfxCategory.EMPHASIS,
                    intensity = ((heightRatio * 8f).coerceIn(0.45f, 0.95f)),
                    isPureSfx = false
                )
            }
        }
        return null
    }

    fun classifySfx(text: String): SfxMatch? {
        val clean = text.trim()
        if (clean.isEmpty()) return null

        val cat = when {
            impactPattern.containsMatchIn(clean) -> SfxCategory.IMPACT
            crashPattern.containsMatchIn(clean) -> SfxCategory.CRASH
            slashPattern.containsMatchIn(clean) -> SfxCategory.SLASH
            whooshPattern.containsMatchIn(clean) -> SfxCategory.WHOOSH
            heartbeatPattern.containsMatchIn(clean) -> SfxCategory.HEARTBEAT
            electricPattern.containsMatchIn(clean) -> SfxCategory.ELECTRIC
            liquidPattern.containsMatchIn(clean) -> SfxCategory.LIQUID
            footstepPattern.containsMatchIn(clean) -> SfxCategory.FOOTSTEP
            ambientPattern.containsMatchIn(clean) -> SfxCategory.AMBIENT
            else -> return null
        }

        val intensity = when {
            clean.contains("!!") || clean.length >= 7 -> 0.88f
            clean.contains("!") || clean.contains("~") -> 0.72f
            else -> 0.56f
        }
        return SfxMatch(category = cat, intensity = intensity, isPureSfx = false)
    }

    /**
     * Procedurally synthesizes Manga_Voice SFX directly to low-latency Android PCM AudioTrack.
     */
    suspend fun playProceduralSfx(category: SfxCategory, intensity: Float = 0.7f, volume: Float = 0.65f) {
        withContext(Dispatchers.IO) {
            runCatching {
                val sampleRate = 22050
                val durationSec = when (category) {
                    SfxCategory.IMPACT, SfxCategory.CRASH -> 0.34f + intensity * 0.16f
                    SfxCategory.HEARTBEAT -> 0.44f
                    SfxCategory.SLASH, SfxCategory.WHOOSH -> 0.30f + intensity * 0.22f
                    else -> 0.28f + intensity * 0.16f
                }
                val numSamples = max(1024, (sampleRate * durationSec).toInt())
                val pcm = ShortArray(numSamples)
                val masterGain = (volume * (0.45f + intensity * 0.55f)).coerceIn(0.1f, 0.95f)
                var lpPrev = 0.0
                var hpPrev = 0.0
                var lastNoise = 0.0

                for (i in 0 until numSamples) {
                    val t = i.toDouble() / sampleRate
                    val env = exp(-4.8 * t / durationSec) * (if (i < 160) i / 160.0 else 1.0)
                    val white = Random.nextDouble(-1.0, 1.0)

                    val sample = when (category) {
                        SfxCategory.IMPACT, SfxCategory.CRASH -> {
                            val freq = 95.0 - 45.0 * (t / durationSec)
                            val bass = sin(2.0 * PI * freq * t)
                            lpPrev = lpPrev * 0.72 + white * 0.28
                            val crack = if (category == SfxCategory.CRASH) white * 0.55 else lpPrev * 0.45
                            (bass * 0.70 + crack) * env
                        }
                        SfxCategory.SLASH, SfxCategory.WHOOSH, SfxCategory.EMPHASIS -> {
                            val hp = white - lastNoise * 0.85
                            lastNoise = white
                            val sweep = if (category == SfxCategory.SLASH) 0.38 * sin(2.0 * PI * (1200.0 - 700.0 * t / durationSec) * t) else 0.0
                            val windEnv = sin(PI * (t / durationSec).coerceIn(0.0, 1.0))
                            (hp * 0.45 + sweep) * windEnv
                        }
                        SfxCategory.HEARTBEAT -> {
                            val beat1 = if (t < 0.14) sin(2.0 * PI * 76.0 * t) * exp(-18.0 * t) else 0.0
                            val beat2 = if (t > 0.18 && t < 0.36) sin(2.0 * PI * 64.0 * (t - 0.18)) * exp(-14.0 * (t - 0.18)) else 0.0
                            beat1 + beat2 * 0.85
                        }
                        SfxCategory.ELECTRIC -> {
                            val saw = 2.0 * ((t * 145.0) % 1.0) - 1.0
                            hpPrev = white - lpPrev * 0.65
                            lpPrev = white
                            (saw * 0.35 + hpPrev * 0.45) * env
                        }
                        SfxCategory.LIQUID -> {
                            val bubbleFreq = 320.0 + 380.0 * sin(2.0 * PI * 14.0 * t)
                            lpPrev = lpPrev * 0.84 + white * 0.16
                            (sin(2.0 * PI * bubbleFreq * t) * 0.45 + lpPrev * 0.55) * env
                        }
                        SfxCategory.FOOTSTEP -> {
                            val tapEnv = exp(-26.0 * t)
                            val tap = sin(2.0 * PI * 125.0 * t) * 0.75 + white * 0.25
                            tap * tapEnv
                        }
                        SfxCategory.AMBIENT -> {
                            (sin(2.0 * PI * 88.0 * t) * 0.55 + sin(2.0 * PI * 132.0 * t) * 0.25) * sin(PI * t / durationSec)
                        }
                    }

                    val clamped = (sample * masterGain * Short.MAX_VALUE).toInt()
                        .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
                    pcm[i] = clamped.toShort()
                }

                val track = AudioTrack.Builder()
                    .setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_MEDIA)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                            .build()
                    )
                    .setAudioFormat(
                        AudioFormat.Builder()
                            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .setSampleRate(sampleRate)
                            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                            .build()
                    )
                    .setBufferSizeInBytes(pcm.size * 2)
                    .setTransferMode(AudioTrack.MODE_STATIC)
                    .build()

                track.write(pcm, 0, pcm.size)
                track.play()
                kotlinx.coroutines.delay((durationSec * 1000).toLong() + 60L)
                track.stop()
                track.release()
            }
        }
    }
}
