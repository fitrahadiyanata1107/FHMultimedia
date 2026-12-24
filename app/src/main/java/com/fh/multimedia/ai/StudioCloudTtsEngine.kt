package com.fh.multimedia.ai

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.media.MediaPlayer
import android.media.PlaybackParams
import android.util.Base64
import android.util.Log
import com.fh.multimedia.data.model.SpeakerRole
import com.fh.multimedia.data.model.TtsEngineMode
import com.fh.multimedia.data.model.VoiceEmotion
import com.google.gson.JsonArray
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import kotlin.math.abs
import kotlin.math.min

/**
 * Optional Pro / Studio Neural Actor TTS supporting:
 * 1. Google Gemini 2.5 Flash Preview TTS (natural expressive multi-voice drama actor)
 * 2. OpenAI gpt-4o-mini-tts (steerable acting style instructions + character voices)
 * 3. ElevenLabs Multilingual v2 (ultra-human emotional audiobook synthesis)
 *
 * Designed to fail fast cleanly on network/quota/missing-key errors so ComicTtsManager
 * seamlessly falls back to Offline Sherpa-ONNX Neural or Google Android Expressive TTS.
 */
class StudioCloudTtsEngine(
    private val context: Context,
    baseHttpClient: OkHttpClient? = null
) {
    private val httpClient: OkHttpClient = (baseHttpClient ?: OkHttpClient.Builder().build())
        .newBuilder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(28, TimeUnit.SECONDS)
        .build()

    private val playbackLock = Any()

    @Volatile
    private var activeMediaPlayer: MediaPlayer? = null

    @Volatile
    private var activeAudioTrack: AudioTrack? = null

    @Volatile
    private var activeWaiter: CompletableDeferred<Unit>? = null

    // Small bounded cache (max 14 items) to replay previews/bubbles instantly & conserve API quota
    private val audioCache = object : LinkedHashMap<String, CachedAudio>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, CachedAudio>?): Boolean = size > 14
    }

    private data class CachedAudio(
        val bytes: ByteArray,
        val isRawPcm16: Boolean,
        val sampleRate: Int,
        val extension: String
    )

    // Tracks exhausted/invalid API keys temporarily so offline fallback is instant with zero bubble lag
    private val quotaCooldownUntil = ConcurrentHashMap<String, Long>()
    private val prefetchScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val inFlightRequests = ConcurrentHashMap<String, Deferred<CachedAudio?>>()

    fun clearQuotaCooldown() {
        quotaCooldownUntil.clear()
    }

    fun prefetch(
        mode: TtsEngineMode,
        apiKey: String,
        elevenVoiceId: String,
        text: String,
        role: SpeakerRole,
        emotion: VoiceEmotion,
        langCode: String,
        speed: Float
    ) {
        val cleanText = text.trim()
        val key = apiKey.trim()
        if (!mode.requiresApiKey || cleanText.isBlank() || key.isBlank() || isKeyInCooldown(mode, key)) return
        val cacheKey = buildCacheKey(mode, role, emotion, langCode, elevenVoiceId, cleanText)
        val alreadyCached = synchronized(audioCache) { audioCache.containsKey(cacheKey) }
        if (alreadyCached || inFlightRequests.containsKey(cacheKey)) return

        val job = prefetchScope.async {
            try {
                synthesizeUncached(mode, key, elevenVoiceId, cleanText, role, emotion, langCode, speed)?.also { produced ->
                    synchronized(audioCache) {
                        audioCache[cacheKey] = produced
                    }
                }
            } finally {
                inFlightRequests.remove(cacheKey)
            }
        }
        inFlightRequests.putIfAbsent(cacheKey, job)?.let {
            job.cancel()
        }
    }

    private fun buildCacheKey(
        mode: TtsEngineMode,
        role: SpeakerRole,
        emotion: VoiceEmotion,
        langCode: String,
        elevenVoiceId: String,
        cleanText: String
    ): String = "${mode.name}|${role.name}|${emotion.name}|$langCode|${elevenVoiceId.take(12)}|${cleanText.hashCode()}"

    private fun synthesizeUncached(
        mode: TtsEngineMode,
        key: String,
        elevenVoiceId: String,
        cleanText: String,
        role: SpeakerRole,
        emotion: VoiceEmotion,
        langCode: String,
        speed: Float
    ): CachedAudio? = when (mode) {
        TtsEngineMode.GEMINI_NATIVE_TTS -> synthesizeGeminiTts(key, cleanText, role, emotion, langCode)
        TtsEngineMode.OPENAI_ACTOR_TTS -> synthesizeOpenAiTts(key, cleanText, role, emotion, langCode, speed)
        TtsEngineMode.ELEVENLABS_TTS -> synthesizeElevenLabsTts(key, elevenVoiceId, cleanText, emotion)
        else -> null
    }

    private fun isKeyInCooldown(mode: TtsEngineMode, key: String): Boolean {
        val until = quotaCooldownUntil["${mode.name}:$key"] ?: return false
        if (System.currentTimeMillis() >= until) {
            quotaCooldownUntil.remove("${mode.name}:$key")
            return false
        }
        return true
    }

    private fun markQuotaCooldownIfNeeded(mode: TtsEngineMode, key: String, httpCode: Int) {
        val durationMs = when (httpCode) {
            429, 402 -> 10 * 60 * 1000L // Quota / credits exhausted -> fallback offline for 10 min
            401, 403 -> 5 * 60 * 1000L  // Invalid/blocked key until user updates it in Settings
            else -> 0L
        }
        if (durationMs > 0L) {
            quotaCooldownUntil["${mode.name}:$key"] = System.currentTimeMillis() + durationMs
            Log.w(TAG, "${mode.name} API key entered offline fallback cooldown (${durationMs / 1000}s) due to HTTP $httpCode")
        }
    }

    suspend fun speakSuspend(
        mode: TtsEngineMode,
        apiKey: String,
        elevenVoiceId: String,
        text: String,
        role: SpeakerRole,
        emotion: VoiceEmotion,
        langCode: String,
        speed: Float
    ): Boolean = withContext(Dispatchers.IO) {
        val cleanText = text.trim()
        val key = apiKey.trim()
        if (cleanText.isBlank()) return@withContext true
        if (key.isBlank()) return@withContext false
        if (isKeyInCooldown(mode, key)) return@withContext false

        val cacheKey = buildCacheKey(mode, role, emotion, langCode, elevenVoiceId, cleanText)
        val cached = synchronized(audioCache) { audioCache[cacheKey] }
        val inFlight = inFlightRequests[cacheKey]

        val audio = cached
            ?: inFlight?.await()
            ?: synthesizeUncached(mode, key, elevenVoiceId, cleanText, role, emotion, langCode, speed)?.also { produced ->
                synchronized(audioCache) {
                    audioCache[cacheKey] = produced
                }
            }
            ?: return@withContext false

        return@withContext if (audio.isRawPcm16) {
            val targetSr = audio.sampleRate.coerceIn(8000, 48000)
            playPcm16BytesSuspend(audio.bytes, targetSr, speed)
        } else {
            playCompressedAudioSuspend(audio.bytes, audio.extension, speed)
        }
    }

    fun stop() {
        val waiter: CompletableDeferred<Unit>?
        val mp: MediaPlayer?
        val track: AudioTrack?
        synchronized(playbackLock) {
            waiter = activeWaiter
            activeWaiter = null
            mp = activeMediaPlayer
            activeMediaPlayer = null
            track = activeAudioTrack
            activeAudioTrack = null
        }
        waiter?.complete(Unit)
        if (mp != null) {
            runCatching {
                if (mp.isPlaying) mp.stop()
                mp.reset()
                mp.release()
            }
        }
        if (track != null) {
            runCatching {
                if (track.playState == AudioTrack.PLAYSTATE_PLAYING) track.pause()
                track.flush()
                track.stop()
                track.release()
            }
        }
    }

    private fun synthesizeGeminiTts(
        apiKey: String,
        text: String,
        role: SpeakerRole,
        emotion: VoiceEmotion,
        langCode: String
    ): CachedAudio? {
        return try {
            val voiceName = geminiVoiceFor(role)
            val directorCue = buildDirectorCue(role, emotion, langCode)
            val payload = JsonObject().apply {
                add(
                    "contents",
                    JsonArray().apply {
                        add(
                            JsonObject().apply {
                                add(
                                    "parts",
                                    JsonArray().apply {
                                        add(
                                            JsonObject().apply {
                                                addProperty("text", "$directorCue:\n$text")
                                            }
                                        )
                                    }
                                )
                            }
                        )
                    }
                )
                add(
                    "generationConfig",
                    JsonObject().apply {
                        add("responseModalities", JsonArray().apply { add("AUDIO") })
                        add(
                            "speechConfig",
                            JsonObject().apply {
                                add(
                                    "voiceConfig",
                                    JsonObject().apply {
                                        add(
                                            "prebuiltVoiceConfig",
                                            JsonObject().apply {
                                                addProperty("voiceName", voiceName)
                                            }
                                        )
                                    }
                                )
                            }
                        )
                    }
                )
            }

            val url = "https://generativelanguage.googleapis.com/v1beta/models/gemini-2.5-flash-preview-tts:generateContent?key=$apiKey"
            val request = Request.Builder()
                .url(url)
                .post(payload.toString().toRequestBody(JSON_MEDIA))
                .build()

            httpClient.newCall(request).execute().use { response ->
                val raw = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    Log.w(TAG, "Gemini TTS HTTP ${response.code}: ${raw.take(240)}")
                    markQuotaCooldownIfNeeded(TtsEngineMode.GEMINI_NATIVE_TTS, apiKey, response.code)
                    return null
                }
                val root = JsonParser.parseString(raw).asJsonObject
                val parts = root.getAsJsonArray("candidates")
                    ?.firstOrNull()?.asJsonObject
                    ?.getAsJsonObject("content")
                    ?.getAsJsonArray("parts")
                    ?: return null

                for (elem in parts) {
                    val inlineData = elem.asJsonObject.getAsJsonObject("inlineData") ?: continue
                    val b64 = inlineData.get("data")?.asString ?: continue
                    val mime = inlineData.get("mimeType")?.asString ?: "audio/pcm;rate=24000"
                    val bytes = Base64.decode(b64, Base64.DEFAULT)
                    val rate = Regex("rate=(\\d+)").find(mime)?.groupValues?.getOrNull(1)?.toIntOrNull() ?: 24000

        val bytesToDecode = if (mime.contains("pcm", true) || mime.contains("L16", true)) {
            return CachedAudio(
                bytes = trimPcm16SilenceEdges(bytes, rate),
                isRawPcm16 = true,
                sampleRate = rate,
                extension = "pcm"
            )
        } else if (mime.contains("wav", true)) {
            val pcm = stripWavHeaderIfPresent(bytes)
            val pcmSr = pcm.second ?: rate
            return CachedAudio(
                bytes = trimPcm16SilenceEdges(pcm.first, pcmSr),
                isRawPcm16 = true,
                sampleRate = pcmSr,
                extension = "wav"
            )
        } else {
            val ext = if (mime.contains("ogg", true)) "ogg" else "mp3"
            return CachedAudio(bytes = bytes, isRawPcm16 = false, sampleRate = rate, extension = ext)
        }
                }
                null
            }
        } catch (t: Throwable) {
            Log.w(TAG, "Gemini TTS synthesis failed: ${t.message}")
            null
        }
    }

    private fun synthesizeOpenAiTts(
        apiKey: String,
        text: String,
        role: SpeakerRole,
        emotion: VoiceEmotion,
        langCode: String,
        speed: Float
    ): CachedAudio? {
        return try {
            val voice = openAiVoiceFor(role)
            val instructions = buildDirectorCue(role, emotion, langCode) +
                ". Speak fluently and warmly like a human audiobook actor with zero robotic pauses."
            val payload = JsonObject().apply {
                addProperty("model", "gpt-4o-mini-tts")
                addProperty("voice", voice)
                addProperty("input", text)
                addProperty("instructions", instructions)
                addProperty("response_format", "mp3")
                addProperty("speed", speed.coerceIn(0.5f, 2.0f))
            }

            val request = Request.Builder()
                .url("https://api.openai.com/v1/audio/speech")
                .header("Authorization", "Bearer $apiKey")
                .post(payload.toString().toRequestBody(JSON_MEDIA))
                .build()

            httpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    val err = response.body?.string().orEmpty()
                    Log.w(TAG, "OpenAI TTS HTTP ${response.code}: ${err.take(240)}")
                    markQuotaCooldownIfNeeded(TtsEngineMode.OPENAI_ACTOR_TTS, apiKey, response.code)
                    return null
                }
                val bytes = response.body?.bytes() ?: return null
                if (bytes.isEmpty()) return null
                CachedAudio(bytes = bytes, isRawPcm16 = false, sampleRate = 24000, extension = "mp3")
            }
        } catch (t: Throwable) {
            Log.w(TAG, "OpenAI TTS synthesis failed: ${t.message}")
            null
        }
    }

    private fun synthesizeElevenLabsTts(
        apiKey: String,
        voiceId: String,
        text: String,
        emotion: VoiceEmotion
    ): CachedAudio? {
        return try {
            val cleanVoiceId = voiceId.trim().ifBlank { "21m00Tcm4TlvDq8ikWAM" }
            val (stability, style) = when (emotion) {
                VoiceEmotion.EXCITED, VoiceEmotion.ANGRY, VoiceEmotion.TERRIFIED, VoiceEmotion.URGENT -> 0.30 to 0.82
                VoiceEmotion.TRIUMPHANT, VoiceEmotion.CRYING, VoiceEmotion.SARCASTIC -> 0.36 to 0.72
                VoiceEmotion.SAD, VoiceEmotion.WHISPER, VoiceEmotion.MYSTERIOUS -> 0.44 to 0.58
                VoiceEmotion.TENDER -> 0.48 to 0.48
                VoiceEmotion.NEUTRAL -> 0.55 to 0.35
            }
            val payload = JsonObject().apply {
                addProperty("text", text)
                addProperty("model_id", "eleven_multilingual_v2")
                add(
                    "voice_settings",
                    JsonObject().apply {
                        addProperty("stability", stability)
                        addProperty("similarity_boost", 0.80)
                        addProperty("style", style)
                        addProperty("use_speaker_boost", true)
                    }
                )
            }

            val request = Request.Builder()
                .url("https://api.elevenlabs.io/v1/text-to-speech/$cleanVoiceId")
                .header("xi-api-key", apiKey)
                .header("Accept", "audio/mpeg")
                .post(payload.toString().toRequestBody(JSON_MEDIA))
                .build()

            httpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    val err = response.body?.string().orEmpty()
                    Log.w(TAG, "ElevenLabs TTS HTTP ${response.code}: ${err.take(240)}")
                    markQuotaCooldownIfNeeded(TtsEngineMode.ELEVENLABS_TTS, apiKey, response.code)
                    return null
                }
                val bytes = response.body?.bytes() ?: return null
                if (bytes.isEmpty()) return null
                CachedAudio(bytes = bytes, isRawPcm16 = false, sampleRate = 44100, extension = "mp3")
            }
        } catch (t: Throwable) {
            Log.w(TAG, "ElevenLabs TTS synthesis failed: ${t.message}")
            null
        }
    }

    private suspend fun playPcm16BytesSuspend(bytes: ByteArray, sampleRate: Int, speed: Float): Boolean {
        if (bytes.size < 2) return false
        stop()

        val sampleCount = bytes.size / 2
        val shorts = ShortArray(sampleCount)
        ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer().get(shorts)

        val minBuf = AudioTrack.getMinBufferSize(
            sampleRate,
            AudioFormat.CHANNEL_OUT_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        ).coerceAtLeast(shorts.size * 2)

        val track = AudioTrack.Builder()
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build()
            )
            .setAudioFormat(
                AudioFormat.Builder()
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setSampleRate(sampleRate)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                    .build()
            )
            .setBufferSizeInBytes(minBuf)
            .setTransferMode(AudioTrack.MODE_STREAM)
            .build()

        val clampedSpeed = speed.coerceIn(0.70f, 2.25f)

        val waiter = CompletableDeferred<Unit>()
        synchronized(playbackLock) {
            activeAudioTrack = track
            activeWaiter = waiter
        }

        track.setNotificationMarkerPosition(shorts.size)
        track.setPlaybackPositionUpdateListener(object : AudioTrack.OnPlaybackPositionUpdateListener {
            override fun onMarkerReached(t: AudioTrack?) {
                waiter.complete(Unit)
            }

            override fun onPeriodicNotification(t: AudioTrack?) = Unit
        })

        val durationMs = ((shorts.size.toDouble() / (sampleRate.toDouble() * clampedSpeed)) * 1000.0).toLong().coerceAtLeast(220L)

        return try {
            track.play()
            if (abs(clampedSpeed - 1.0f) > 0.04f) {
                runCatching {
                    track.playbackParams = PlaybackParams().setSpeed(clampedSpeed)
                }
            }
            var offset = 0
            while (offset < shorts.size && !waiter.isCompleted) {
                val chunk = min(4096, shorts.size - offset)
                val written = track.write(shorts, offset, chunk, AudioTrack.WRITE_BLOCKING)
                if (written <= 0) break
                offset += written
            }
            withTimeoutOrNull(durationMs + 2000L) {
                waiter.await()
            }
            true
        } catch (t: CancellationException) {
            stop()
            throw t
        } finally {
            synchronized(playbackLock) {
                if (activeAudioTrack === track) activeAudioTrack = null
                if (activeWaiter === waiter) activeWaiter = null
            }
            runCatching {
                track.setPlaybackPositionUpdateListener(null)
                if (track.playState == AudioTrack.PLAYSTATE_PLAYING) track.stop()
                track.release()
            }
        }
    }

    private suspend fun playCompressedAudioSuspend(bytes: ByteArray, ext: String, speed: Float): Boolean {
        if (bytes.isEmpty()) return false
        stop()

        val tempFile = File(context.cacheDir, "studio_tts_${System.nanoTime()}.$ext")
        tempFile.writeBytes(bytes)

        val waiter = CompletableDeferred<Unit>()
        val player = MediaPlayer()
        synchronized(playbackLock) {
            activeMediaPlayer = player
            activeWaiter = waiter
        }

        return try {
            player.setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build()
            )
            player.setDataSource(tempFile.absolutePath)
            player.prepare()
            runCatching {
                val clampedSpeed = speed.coerceIn(0.6f, 2.0f)
                if (kotlin.math.abs(clampedSpeed - 1.0f) > 0.04f) {
                    player.playbackParams = PlaybackParams().setSpeed(clampedSpeed)
                }
            }
            val durationMs = player.duration.toLong().coerceAtLeast(1500L)
            player.setOnCompletionListener { waiter.complete(Unit) }
            player.setOnErrorListener { _, _, _ ->
                waiter.complete(Unit)
                true
            }
            player.start()
            withTimeoutOrNull(durationMs + 2500L) {
                waiter.await()
            }
            true
        } catch (t: CancellationException) {
            stop()
            throw t
        } catch (t: Throwable) {
            Log.w(TAG, "Studio MediaPlayer failed: ${t.message}")
            false
        } finally {
            synchronized(playbackLock) {
                if (activeMediaPlayer === player) activeMediaPlayer = null
                if (activeWaiter === waiter) activeWaiter = null
            }
            runCatching {
                if (player.isPlaying) player.stop()
                player.reset()
                player.release()
            }
            tempFile.delete()
        }
    }

    private fun trimPcm16SilenceEdges(bytes: ByteArray, sampleRate: Int): ByteArray {
        val sampleCount = bytes.size / 2
        if (sampleCount < sampleRate / 4) return bytes
        val shorts = ShortArray(sampleCount)
        ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer().get(shorts)

        val threshold = 180
        var firstNonSilent = 0
        while (firstNonSilent < sampleCount && kotlin.math.abs(shorts[firstNonSilent].toInt()) < threshold) {
            firstNonSilent++
        }
        var lastNonSilent = sampleCount - 1
        while (lastNonSilent > firstNonSilent && kotlin.math.abs(shorts[lastNonSilent].toInt()) < threshold) {
            lastNonSilent--
        }
        val leadPad = (sampleRate * 0.025).toInt()
        val tailPad = (sampleRate * 0.055).toInt()
        val start = (firstNonSilent - leadPad).coerceAtLeast(0)
        val end = (lastNonSilent + tailPad).coerceAtMost(sampleCount - 1)
        if (start >= end || (end - start) < sampleRate / 8) return bytes
        val startByte = start * 2
        val endByte = ((end + 1) * 2).coerceAtMost(bytes.size)
        return bytes.copyOfRange(startByte, endByte)
    }

    private fun stripWavHeaderIfPresent(bytes: ByteArray): Pair<ByteArray, Int?> {
        if (bytes.size <= 44) return bytes to null
        val riff = String(bytes, 0, 4, Charsets.US_ASCII)
        if (riff != "RIFF") return bytes to null
        val sr = ByteBuffer.wrap(bytes, 24, 4).order(ByteOrder.LITTLE_ENDIAN).int
        val pcm = bytes.copyOfRange(44, bytes.size)
        return pcm to sr
    }

    private fun geminiVoiceFor(role: SpeakerRole): String = when (role) {
        SpeakerRole.ADULT_FEMALE -> "Aoede"
        SpeakerRole.YOUNG_WOMAN -> "Kore"
        SpeakerRole.CUTE_GIRL, SpeakerRole.GIRL -> "Leda"
        SpeakerRole.BOY -> "Puck"
        SpeakerRole.ADULT_MALE, SpeakerRole.YOUNG_MAN -> "Orus"
        SpeakerRole.ELDER -> "Charon"
        SpeakerRole.ELDER_FEMALE -> "Kore"
        SpeakerRole.VILLAIN_MALE, SpeakerRole.MONSTER -> "Fenrir"
        SpeakerRole.NARRATOR, SpeakerRole.SYSTEM_AI -> "Zephyr"
    }

    private fun openAiVoiceFor(role: SpeakerRole): String = when (role) {
        SpeakerRole.ADULT_FEMALE -> "nova"
        SpeakerRole.YOUNG_WOMAN -> "coral"
        SpeakerRole.CUTE_GIRL, SpeakerRole.GIRL -> "shimmer"
        SpeakerRole.BOY -> "ballad"
        SpeakerRole.ADULT_MALE -> "echo"
        SpeakerRole.YOUNG_MAN -> "ash"
        SpeakerRole.ELDER -> "sage"
        SpeakerRole.ELDER_FEMALE -> "nova"
        SpeakerRole.VILLAIN_MALE, SpeakerRole.MONSTER -> "onyx"
        SpeakerRole.NARRATOR -> "fable"
        SpeakerRole.SYSTEM_AI -> "alloy"
    }

    private fun buildDirectorCue(role: SpeakerRole, emotion: VoiceEmotion, langCode: String): String {
        val langCue = if (langCode.startsWith("en", true)) "in natural English" else "in natural conversational Indonesian"
        val roleCue = when (role) {
            SpeakerRole.NARRATOR -> "as an engaging cinematic comic storyteller"
            SpeakerRole.ADULT_MALE -> "as an adult male comic character"
            SpeakerRole.YOUNG_MAN -> "as a charismatic young male protagonist"
            SpeakerRole.VILLAIN_MALE -> "as a calculating ruthless villain"
            SpeakerRole.ADULT_FEMALE -> "as an adult female comic character"
            SpeakerRole.YOUNG_WOMAN -> "as a vibrant female heroine"
            SpeakerRole.CUTE_GIRL -> "as a cheerful lively young girl"
            SpeakerRole.BOY -> "as a spirited young boy"
            SpeakerRole.GIRL -> "as a bright little girl"
            SpeakerRole.ELDER -> "as a wise elderly grandfather mentor"
            SpeakerRole.ELDER_FEMALE -> "as a warm wise grandmother mentor"
            SpeakerRole.MONSTER -> "as a deep menacing monster"
            SpeakerRole.SYSTEM_AI -> "as a crisp futuristic game system AI"
        }
        val emoCue = when (emotion) {
            VoiceEmotion.EXCITED -> "with thrilled, energetic excitement"
            VoiceEmotion.TRIUMPHANT -> "with bold heroic triumph"
            VoiceEmotion.ANGRY -> "with sharp, fierce anger"
            VoiceEmotion.TERRIFIED -> "with trembling terror and panic"
            VoiceEmotion.SAD -> "with soft, sorrowful emotion"
            VoiceEmotion.CRYING -> "with tearful, heartfelt emotion"
            VoiceEmotion.TENDER -> "with gentle warm tenderness"
            VoiceEmotion.WHISPER -> "in a hushed intimate whisper"
            VoiceEmotion.URGENT -> "with urgent high-stakes intensity"
            VoiceEmotion.SARCASTIC -> "with dry, biting sarcasm"
            VoiceEmotion.MYSTERIOUS -> "with quiet, mysterious intrigue"
            VoiceEmotion.NEUTRAL -> "with flowing natural pacing"
        }
        return "Read only the dialogue line aloud $langCue, acting $roleCue $emoCue. Speak briskly, smoothly, and crisply at a lively conversational tempo without sluggish pauses."
    }

    companion object {
        private const val TAG = "AIComicStudioTts"
        private val JSON_MEDIA = "application/json; charset=utf-8".toMediaType()
    }
}
