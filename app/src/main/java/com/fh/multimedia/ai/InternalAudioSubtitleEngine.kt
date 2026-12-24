package com.fh.multimedia.ai

import android.annotation.SuppressLint
import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioPlaybackCaptureConfiguration
import android.media.AudioRecord
import android.media.projection.MediaProjection
import android.os.Build
import android.util.Base64
import android.util.Log
import com.fh.multimedia.data.remote.TranslateService
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.atomic.AtomicLong
import kotlin.math.sqrt

/**
 * Real-time internal device audio capture + multi-tier STT & natural Indonesian translation engine:
 * 1. Captures internal playback audio ONLY via [AudioPlaybackCaptureConfiguration] (Android 10+ / API 29+),
 *    never touching the device microphone so ambient room noise is completely excluded.
 * 2. Pipeline priority for each non-silent 3.5s audio chunk:
 *    - **Gemini 2.5 Flash API** (direct multimodal audio transcription + natural Indonesian translation)
 *    - **OpenAI Whisper API** (`whisper-1` transcription) + **Gemini Flash** / **ML Kit** natural Indonesian translation
 *    - **ML Kit Translation** fallback via [TranslateService]
 */
class InternalAudioSubtitleEngine(
    private val okHttpClient: OkHttpClient,
    private val translateService: TranslateService
) {
    companion object {
        private const val TAG = "FHInternalAudioSub"
        private const val SAMPLE_RATE = 16_000
        private const val CHANNEL_CONFIG = AudioFormat.CHANNEL_IN_MONO
        private const val AUDIO_FORMAT = AudioFormat.ENCODING_PCM_16BIT
        private const val MAX_CHUNK_SECONDS = 2.0f
        private const val MIN_CHUNK_SECONDS = 0.7f
        private const val SILENCE_FLUSH_SECONDS = 0.35f
        private const val MAX_RESULT_AGE_MS = 3_500L
        private const val SILENCE_RMS_THRESHOLD = 160.0
    }

    private var captureJob: Job? = null
    private var activeRecord: AudioRecord? = null
    private val chunkSeq = AtomicLong(0L)
    private val displayedSeq = AtomicLong(0L)

    /**
     * Starts capturing internal audio from [mediaProjection] and emitting natural Indonesian subtitle text.
     */
    @SuppressLint("MissingPermission")
    fun start(
        scope: CoroutineScope,
        mediaProjection: MediaProjection,
        sourceLang: String,
        targetLang: String,
        geminiApiKey: String,
        whisperApiKey: String,
        onSubtitleText: (String) -> Unit,
        onStatusChanged: (String) -> Unit
    ) {
        stop()
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            onStatusChanged("Internal audio capture membutuhkan Android 10 (API 29) ke atas.")
            return
        }

        val captureConfig = AudioPlaybackCaptureConfiguration.Builder(mediaProjection)
            .addMatchingUsage(AudioAttributes.USAGE_MEDIA)
            .addMatchingUsage(AudioAttributes.USAGE_GAME)
            .addMatchingUsage(AudioAttributes.USAGE_UNKNOWN)
            .build()

        val format = AudioFormat.Builder()
            .setEncoding(AUDIO_FORMAT)
            .setSampleRate(SAMPLE_RATE)
            .setChannelMask(CHANNEL_CONFIG)
            .build()

        val minBuf = AudioRecord.getMinBufferSize(SAMPLE_RATE, CHANNEL_CONFIG, AUDIO_FORMAT)
            .coerceAtLeast(SAMPLE_RATE * 2)
        val chunkBytes = (SAMPLE_RATE * 2 * MAX_CHUNK_SECONDS).toInt()
        val minChunkBytes = (SAMPLE_RATE * 2 * MIN_CHUNK_SECONDS).toInt()
        val silenceFlushBytes = (SAMPLE_RATE * 2 * SILENCE_FLUSH_SECONDS).toInt()

        val recorder = runCatching {
            AudioRecord.Builder()
                .setAudioFormat(format)
                .setBufferSizeInBytes(maxOf(minBuf * 2, chunkBytes))
                .setAudioPlaybackCaptureConfig(captureConfig)
                .build()
        }.getOrElse { err ->
            Log.e(TAG, "Failed to initialize AudioRecord playback capture", err)
            onStatusChanged("Gagal membuka internal audio capture: ${err.localizedMessage}")
            return
        }

        activeRecord = recorder
        onStatusChanged("Internal audio aktif (Gemini Flash + Whisper + ML Kit)")

        captureJob = scope.launch(Dispatchers.IO) {
            val readBuf = ByteArray(4096)
            val chunkStream = ByteArrayOutputStream(chunkBytes)
            var trailingSilenceBytes = 0
            var chunkHasSpeech = false
            try {
                recorder.startRecording()
                while (currentCoroutineContext().isActive) {
                    val read = recorder.read(readBuf, 0, readBuf.size)
                    if (read > 0) {
                        val frameRms = computeRms(readBuf, read)
                        if (frameRms >= SILENCE_RMS_THRESHOLD) {
                            chunkHasSpeech = true
                            trailingSilenceBytes = 0
                        } else if (chunkHasSpeech) {
                            trailingSilenceBytes += read
                        }
                        chunkStream.write(readBuf, 0, read)
                        val shouldFlush = chunkStream.size() >= chunkBytes ||
                            (chunkHasSpeech && chunkStream.size() >= minChunkBytes && trailingSilenceBytes >= silenceFlushBytes)
                        if (shouldFlush) {
                            val pcm = chunkStream.toByteArray()
                            val hadSpeech = chunkHasSpeech
                            chunkStream.reset()
                            trailingSilenceBytes = 0
                            chunkHasSpeech = false
                            if (hadSpeech && computeRms(pcm) >= SILENCE_RMS_THRESHOLD * 0.7) {
                                val mySeq = chunkSeq.incrementAndGet()
                                val capturedAtMs = System.currentTimeMillis()
                                val wav = wrapPcmAsWav(pcm, SAMPLE_RATE, 1, 16)
                                scope.launch(Dispatchers.IO) {
                                    val result = transcribeAndTranslate(
                                        wavBytes = wav,
                                        sourceLang = sourceLang,
                                        targetLang = targetLang,
                                        geminiApiKey = geminiApiKey,
                                        whisperApiKey = whisperApiKey,
                                        onStatusChanged = onStatusChanged
                                    )
                                    val ageMs = System.currentTimeMillis() - capturedAtMs
                                    if (result.isNotBlank() && ageMs <= MAX_RESULT_AGE_MS && mySeq >= displayedSeq.get()) {
                                        displayedSeq.set(mySeq)
                                        onStatusChanged("")
                                        onSubtitleText(result)
                                    }
                                }
                            }
                        }
                    }
                }
            } catch (_: CancellationException) {
                // Normal shutdown
            } catch (e: Exception) {
                Log.w(TAG, "Internal audio capture loop stopped: ${e.message}")
                onStatusChanged("Internal audio berhenti: ${e.localizedMessage ?: "error"}")
            } finally {
                runCatching { recorder.stop() }
                runCatching { recorder.release() }
                if (activeRecord === recorder) activeRecord = null
            }
        }
    }

    /** Stops internal audio capture and releases [AudioRecord] immediately. */
    fun stop() {
        captureJob?.cancel()
        captureJob = null
        activeRecord?.let { rec ->
            runCatching { rec.stop() }
            runCatching { rec.release() }
        }
        activeRecord = null
    }

    private suspend fun transcribeAndTranslate(
        wavBytes: ByteArray,
        sourceLang: String,
        targetLang: String,
        geminiApiKey: String,
        whisperApiKey: String,
        onStatusChanged: (String) -> Unit
    ): String {
        val cleanGeminiKey = geminiApiKey.trim()
        val cleanWhisperKey = whisperApiKey.trim()

        if (cleanGeminiKey.isBlank() && cleanWhisperKey.isBlank()) {
            onStatusChanged("Isi API Key Gemini atau Whisper di Settings untuk Live Subtitle AI")
            return ""
        }

        // 1) Primary: Gemini 2.5 Flash direct multimodal audio -> natural Indonesian
        if (cleanGeminiKey.isNotBlank()) {
            val geminiText = callGeminiAudioTranslate(wavBytes, sourceLang, targetLang, cleanGeminiKey, onStatusChanged)
            if (!geminiText.isNullOrBlank()) return geminiText
        }

        // 2) Secondary: OpenAI Whisper API transcript -> Gemini Flash / ML Kit natural Indonesian translation
        if (cleanWhisperKey.isNotBlank()) {
            val transcript = callWhisperTranscribe(wavBytes, sourceLang, cleanWhisperKey, onStatusChanged)
            if (!transcript.isNullOrBlank()) {
                return translateToNaturalIndonesian(
                    text = transcript,
                    targetLang = targetLang,
                    geminiApiKey = cleanGeminiKey
                )
            }
        }

        return ""
    }

    /**
     * Translates text into natural Indonesian using **Gemini Flash API** first,
     * falling back seamlessly to **ML Kit / TranslateService** offline/online.
     */
    suspend fun translateToNaturalIndonesian(
        text: String,
        targetLang: String = "id",
        geminiApiKey: String = ""
    ): String {
        val clean = text.trim()
        if (clean.isBlank()) return ""
        val key = geminiApiKey.trim()
        if (key.isNotBlank() && targetLang.startsWith("id", ignoreCase = true)) {
            val natural = callGeminiTextTranslate(clean, key)
            if (!natural.isNullOrBlank()) return natural
        }
        return runCatching {
            translateService.translate(clean, targetLang = targetLang, domain = TranslationDomain.VIDEO_SUBTITLE)
        }.getOrDefault(clean)
    }

    private fun callGeminiAudioTranslate(
        wavBytes: ByteArray,
        sourceLang: String,
        targetLang: String,
        apiKey: String,
        onStatusChanged: (String) -> Unit
    ): String? = runCatching {
        val base64Audio = Base64.encodeToString(wavBytes, Base64.NO_WRAP)
        val prompt = """
            Listen to this short video audio clip (hint language: $sourceLang).
            Transcribe the spoken dialogue and translate it into natural, concise conversational Indonesian (target: $targetLang) suitable for live video subtitles.
            If the speaker is already speaking Indonesian, output the clean Indonesian transcript as-is.
            If there is only music, noise, or silence, return an empty string.
            Output ONLY the final subtitle line without quotes, labels, or explanations.
        """.trimIndent()

        val payload = JSONObject().apply {
            put(
                "contents",
                JSONArray().put(
                    JSONObject().put(
                        "parts",
                        JSONArray()
                            .put(JSONObject().put("text", prompt))
                            .put(
                                JSONObject().put(
                                    "inline_data",
                                    JSONObject()
                                        .put("mime_type", "audio/wav")
                                        .put("data", base64Audio)
                                )
                            )
                    )
                )
            )
            put("generationConfig", JSONObject().put("temperature", 0.2).put("maxOutputTokens", 120))
        }

        val req = Request.Builder()
            .url("https://generativelanguage.googleapis.com/v1beta/models/gemini-3.1-flash-lite:generateContent")
            .header("x-goog-api-key", apiKey)
            .post(payload.toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
            .build()

        okHttpClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) {
                onStatusChanged("Gemini API error: HTTP ${resp.code}")
                return@use null
            }
            val body = resp.body?.string().orEmpty()
            val root = JSONObject(body)
            root.optJSONArray("candidates")
                ?.optJSONObject(0)
                ?.optJSONObject("content")
                ?.optJSONArray("parts")
                ?.optJSONObject(0)
                ?.optString("text")
                ?.trim()
                ?.takeIf { it.isNotBlank() && !it.equals("null", ignoreCase = true) }
        }
    }.getOrNull()

    private fun callGeminiTextTranslate(text: String, apiKey: String): String? = runCatching {
        val prompt = """
            Terjemahkan kalimat berikut ke Bahasa Indonesia yang alami, luwes, dan enak dibaca sebagai subtitle/narasi (bukan terjemahan kaku kata-per-kata).
            Jika teks sudah berbahasa Indonesia, rapikan saja tanda baca tanpa mengubah makna.
            Keluarkan HANYA hasil terjemahan akhir.

            Teks: $text
        """.trimIndent()

        val payload = JSONObject().apply {
            put(
                "contents",
                JSONArray().put(
                    JSONObject().put("parts", JSONArray().put(JSONObject().put("text", prompt)))
                )
            )
            put("generationConfig", JSONObject().put("temperature", 0.25).put("maxOutputTokens", 200))
        }

        val req = Request.Builder()
            .url("https://generativelanguage.googleapis.com/v1beta/models/gemini-3.1-flash-lite:generateContent")
            .header("x-goog-api-key", apiKey)
            .post(payload.toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
            .build()

        okHttpClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return@use null
            val root = JSONObject(resp.body?.string().orEmpty())
            root.optJSONArray("candidates")
                ?.optJSONObject(0)
                ?.optJSONObject("content")
                ?.optJSONArray("parts")
                ?.optJSONObject(0)
                ?.optString("text")
                ?.trim()
                ?.takeIf { it.isNotBlank() }
        }
    }.getOrNull()

    private fun callWhisperTranscribe(
        wavBytes: ByteArray,
        sourceLang: String,
        openAiApiKey: String,
        onStatusChanged: (String) -> Unit
    ): String? = runCatching {
        val isoLang = sourceLang.substringBefore("-").lowercase().takeIf { it.length == 2 } ?: ""
        val multipartBuilder = MultipartBody.Builder()
            .setType(MultipartBody.FORM)
            .addFormDataPart("model", "whisper-1")
            .addFormDataPart(
                "file",
                "chunk.wav",
                wavBytes.toRequestBody("audio/wav".toMediaType())
            )
        if (isoLang.isNotBlank()) {
            multipartBuilder.addFormDataPart("language", isoLang)
        }

        val req = Request.Builder()
            .url("https://api.openai.com/v1/audio/transcriptions")
            .header("Authorization", "Bearer $openAiApiKey")
            .post(multipartBuilder.build())
            .build()

        okHttpClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) {
                onStatusChanged("Whisper API error: HTTP ${resp.code}")
                return@use null
            }
            val text = JSONObject(resp.body?.string().orEmpty()).optString("text").trim()
            text.takeIf { it.isNotBlank() }
        }
    }.getOrNull()

    private fun computeRms(pcm16: ByteArray, length: Int = pcm16.size): Double {
        var sumSq = 0.0
        var count = 0
        var i = 0
        while (i + 1 < length) {
            val lo = pcm16[i].toInt() and 0xFF
            val hi = pcm16[i + 1].toInt()
            val sample = ((hi shl 8) or lo).toShort().toDouble()
            sumSq += sample * sample
            count++
            i += 2
        }
        return if (count > 0) sqrt(sumSq / count) else 0.0
    }

    private fun wrapPcmAsWav(pcm: ByteArray, sampleRate: Int, channels: Int, bitsPerSample: Int): ByteArray {
        val byteRate = sampleRate * channels * bitsPerSample / 8
        val blockAlign = (channels * bitsPerSample / 8).toShort()
        val header = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN)
        header.put("RIFF".toByteArray(Charsets.US_ASCII))
        header.putInt(36 + pcm.size)
        header.put("WAVE".toByteArray(Charsets.US_ASCII))
        header.put("fmt ".toByteArray(Charsets.US_ASCII))
        header.putInt(16)
        header.putShort(1) // PCM
        header.putShort(channels.toShort())
        header.putInt(sampleRate)
        header.putInt(byteRate)
        header.putShort(blockAlign)
        header.putShort(bitsPerSample.toShort())
        header.put("data".toByteArray(Charsets.US_ASCII))
        header.putInt(pcm.size)
        return header.array() + pcm
    }
}
