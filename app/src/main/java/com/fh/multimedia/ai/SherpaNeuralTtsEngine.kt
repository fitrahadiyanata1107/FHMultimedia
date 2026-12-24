package com.fh.multimedia.ai

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.util.Log
import com.fh.multimedia.data.model.SpeakerRole
import com.fh.multimedia.data.model.VoiceEmotion
import com.k2fsa.sherpa.onnx.OfflineTts
import com.k2fsa.sherpa.onnx.OfflineTtsConfig
import com.k2fsa.sherpa.onnx.OfflineTtsModelConfig
import com.k2fsa.sherpa.onnx.OfflineTtsVitsModelConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import org.apache.commons.compress.archivers.tar.TarArchiveInputStream
import org.apache.commons.compress.compressors.bzip2.BZip2CompressorInputStream
import java.io.BufferedInputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.util.concurrent.TimeUnit
import kotlin.math.min
import kotlin.math.roundToInt

data class SherpaVoicePack(
    val id: String,
    val title: String,
    val languageLabel: String,
    val approxSizeMb: Int,
    val downloadUrl: String,
    val speakerCountLabel: String,
    val description: String
)

data class SherpaUiState(
    val downloadedIds: Set<String> = emptySet(),
    val activeLoadedModelId: String? = null,
    val downloadingModelId: String? = null,
    val downloadProgress: Float = 0f,
    val statusMessage: String = ""
)

/**
 * Offline Neural VITS/Piper TTS engine powered by Sherpa-ONNX.
 * Runs 100% on-device with zero API keys, zero internet needed after downloading the voice pack,
 * and clean explicit memory management (loads on demand, frees native ONNX memory when released).
 */
class SherpaNeuralTtsEngine(
    private val context: Context,
    baseHttpClient: OkHttpClient? = null
) {
    private val httpClient: OkHttpClient = (baseHttpClient ?: OkHttpClient.Builder().build())
        .newBuilder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(120, TimeUnit.SECONDS)
        .build()

    private val modelRootDir: File by lazy {
        File(context.filesDir, "sherpa_tts").apply { mkdirs() }
    }

    private val engineMutex = Mutex()
    private val trackLock = Any()

    @Volatile
    private var offlineTts: OfflineTts? = null

    @Volatile
    private var loadedModelId: String? = null

    @Volatile
    private var activeTrack: AudioTrack? = null

    @Volatile
    private var activeWaiter: CompletableDeferred<Unit>? = null

    private val _uiState = MutableStateFlow(SherpaUiState())
    val uiState: StateFlow<SherpaUiState> = _uiState.asStateFlow()

    init {
        refreshDownloadedModels()
    }

    fun refreshDownloadedModels() {
        val ready = AVAILABLE_PACKS
            .filter { isModelDownloaded(it.id) }
            .map { it.id }
            .toSet()
        _uiState.update {
            it.copy(
                downloadedIds = ready,
                activeLoadedModelId = loadedModelId
            )
        }
    }

    fun isModelDownloaded(modelId: String): Boolean {
        val dir = File(modelRootDir, modelId)
        if (!dir.isDirectory) return false
        return findModelFiles(dir) != null
    }

    fun chooseBestDownloadedModel(preferredModelId: String, textLangCode: String): String? {
        if (textLangCode.startsWith("en", ignoreCase = true)) {
            if (isModelDownloaded("en_libritts_multi")) return "en_libritts_multi"
            if (isModelDownloaded("en_lessac_medium")) return "en_lessac_medium"
        }
        if (textLangCode.startsWith("id", ignoreCase = true) || textLangCode.startsWith("ms", ignoreCase = true)) {
            if (isModelDownloaded("id_news_medium")) return "id_news_medium"
        }
        if (isModelDownloaded(preferredModelId)) return preferredModelId
        return AVAILABLE_PACKS.firstOrNull { isModelDownloaded(it.id) }?.id
    }

    suspend fun downloadModel(modelId: String): Result<Unit> = withContext(Dispatchers.IO) {
        val pack = AVAILABLE_PACKS.firstOrNull { it.id == modelId }
            ?: return@withContext Result.failure(IllegalArgumentException("Model $modelId tidak dikenal"))

        if (_uiState.value.downloadingModelId != null) {
            return@withContext Result.failure(IllegalStateException("Sedang mengunduh model lain"))
        }

        val archiveFile = File(modelRootDir, "${modelId}.tar.bz2.part")
        val tempExtractDir = File(modelRootDir, "${modelId}_extract_tmp")
        val targetDir = File(modelRootDir, modelId)

        try {
            _uiState.update {
                it.copy(
                    downloadingModelId = modelId,
                    downloadProgress = 0.02f,
                    statusMessage = "Menghubungkan ke server model ${pack.title}..."
                )
            }

            val request = Request.Builder()
                .url(pack.downloadUrl)
                .header("User-Agent", "FHMultimedia/1.0 Android")
                .build()

            httpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    throw IllegalStateException("HTTP ${response.code} saat mengunduh paket suara")
                }
                val body = response.body ?: throw IllegalStateException("Response body kosong")
                val totalBytes = body.contentLength().coerceAtLeast(pack.approxSizeMb * 1024L * 1024L)
                var downloaded = 0L
                val buffer = ByteArray(16 * 1024)

                FileOutputStream(archiveFile).use { fos ->
                    body.byteStream().use { input ->
                        while (true) {
                            val read = input.read(buffer)
                            if (read <= 0) break
                            fos.write(buffer, 0, read)
                            downloaded += read
                            val fraction = (downloaded.toFloat() / totalBytes.toFloat()).coerceIn(0.02f, 0.80f)
                            _uiState.update {
                                it.copy(
                                    downloadProgress = fraction,
                                    statusMessage = "Mengunduh ${pack.title}: ${(downloaded / 1_048_576f).format1()} MB..."
                                )
                            }
                        }
                    }
                }
            }

            _uiState.update {
                it.copy(
                    downloadProgress = 0.84f,
                    statusMessage = "Mengekstrak model neural ONNX & espeak-ng-data..."
                )
            }

            if (tempExtractDir.exists()) tempExtractDir.deleteRecursively()
            tempExtractDir.mkdirs()

            extractTarBz2(archiveFile, tempExtractDir)

            if (findModelFiles(tempExtractDir) == null) {
                throw IllegalStateException("File .onnx atau tokens.txt tidak ditemukan setelah ekstraksi")
            }

            // Release active model if replacing same id
            if (loadedModelId == modelId) {
                release()
            }

            if (targetDir.exists()) targetDir.deleteRecursively()
            if (!tempExtractDir.renameTo(targetDir)) {
                tempExtractDir.copyRecursively(targetDir, overwrite = true)
                tempExtractDir.deleteRecursively()
            }
            archiveFile.delete()

            refreshDownloadedModels()
            _uiState.update {
                it.copy(
                    downloadingModelId = null,
                    downloadProgress = 1f,
                    statusMessage = "${pack.title} siap dipakai offline."
                )
            }
            Result.success(Unit)
        } catch (t: Throwable) {
            if (t is CancellationException) throw t
            Log.e(TAG, "Failed downloading Sherpa pack $modelId", t)
            archiveFile.delete()
            tempExtractDir.deleteRecursively()
            _uiState.update {
                it.copy(
                    downloadingModelId = null,
                    downloadProgress = 0f,
                    statusMessage = "Gagal mengunduh: ${t.message ?: "Error jaringan"}"
                )
            }
            Result.failure(t)
        }
    }

    suspend fun deleteModel(modelId: String) = withContext(Dispatchers.IO) {
        if (loadedModelId == modelId) {
            release()
        }
        File(modelRootDir, modelId).deleteRecursively()
        refreshDownloadedModels()
        _uiState.update { it.copy(statusMessage = "Paket suara $modelId dihapus untuk hemat penyimpanan.") }
    }

    suspend fun speakSuspend(
        text: String,
        modelId: String,
        role: SpeakerRole,
        emotion: VoiceEmotion,
        speed: Float,
        expressive: Boolean
    ): Boolean = withContext(Dispatchers.IO) {
        val cleanText = text.trim()
        if (cleanText.isBlank()) return@withContext true

        val tts = ensureModelLoaded(modelId) ?: return@withContext false

        return@withContext try {
            val totalSpeakers = runCatching { tts.numSpeakers() }.getOrDefault(1).coerceAtLeast(1)
            val baseSampleRate = runCatching { tts.sampleRate() }.getOrDefault(22050).coerceIn(16000, 48000)

            val sid = selectSpeakerId(role, totalSpeakers)
            val pitchMultiplier = selectPitchMultiplier(role, emotion, totalSpeakers, expressive)
            val emotionTempo = if (expressive) emotionSpeedFactor(emotion) else 1.0f
            // Compensate generation speed slightly when changing playback sample rate so tempo stays crisp
            val genSpeed = (speed * emotionTempo / pitchMultiplier).coerceIn(0.70f, 2.25f)

            val generated = tts.generate(cleanText, sid, genSpeed)
            val floatSamples = generated?.samples ?: return@withContext false
            if (floatSamples.isEmpty()) return@withContext false

            val pcm = floatArrayToPcm16(floatSamples)
            val targetSampleRate = (baseSampleRate * pitchMultiplier).roundToInt().coerceIn(11025, 48000)
            playPcmSuspend(pcm, targetSampleRate)
        } catch (t: Throwable) {
            if (t is CancellationException) throw t
            Log.e(TAG, "Sherpa speak failed for '$cleanText'", t)
            false
        }
    }

    fun stop() {
        val waiter: CompletableDeferred<Unit>?
        val track: AudioTrack?
        synchronized(trackLock) {
            waiter = activeWaiter
            activeWaiter = null
            track = activeTrack
            activeTrack = null
        }
        waiter?.complete(Unit)
        if (track != null) {
            runCatching {
                if (track.playState == AudioTrack.PLAYSTATE_PLAYING) {
                    track.pause()
                }
                track.flush()
                track.stop()
                track.release()
            }
        }
    }

    suspend fun release() {
        stop()
        engineMutex.withLock {
            runCatching { offlineTts?.release() }
            offlineTts = null
            loadedModelId = null
            _uiState.update { it.copy(activeLoadedModelId = null) }
        }
    }

    private suspend fun ensureModelLoaded(modelId: String): OfflineTts? = engineMutex.withLock {
        if (loadedModelId == modelId && offlineTts != null) {
            return@withLock offlineTts
        }
        val dir = File(modelRootDir, modelId)
        val files = findModelFiles(dir) ?: return@withLock null

        runCatching { offlineTts?.release() }
        offlineTts = null
        loadedModelId = null

        return@withLock try {
            val vitsConfig = OfflineTtsVitsModelConfig(
                model = files.onnxFile.absolutePath,
                lexicon = files.lexiconFile?.absolutePath ?: "",
                tokens = files.tokensFile.absolutePath,
                dataDir = files.espeakDir?.absolutePath ?: "",
                dictDir = "",
                noiseScale = 0.667f,
                noiseScaleW = 0.8f,
                lengthScale = 1.0f
            )
            val modelConfig = OfflineTtsModelConfig(
                vits = vitsConfig,
                numThreads = 4,
                debug = false,
                provider = "cpu"
            )
            val config = OfflineTtsConfig(
                model = modelConfig,
                silenceScale = 0.22f
            )
            val instance = OfflineTts(null, config)
            offlineTts = instance
            loadedModelId = modelId
            _uiState.update { it.copy(activeLoadedModelId = modelId) }
            Log.i(TAG, "Loaded Sherpa OfflineTts '$modelId' (${files.onnxFile.name}), speakers=${instance.numSpeakers()}, sr=${instance.sampleRate()}")
            instance
        } catch (t: Throwable) {
            Log.e(TAG, "Unable to initialize Sherpa model $modelId", t)
            null
        }
    }

    private suspend fun playPcmSuspend(pcm: ShortArray, sampleRate: Int): Boolean {
        if (pcm.isEmpty()) return true
        stop()

        val bufferSizeBytes = AudioTrack.getMinBufferSize(
            sampleRate,
            AudioFormat.CHANNEL_OUT_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        ).coerceAtLeast(pcm.size * 2)

        val audioTrack = AudioTrack.Builder()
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
            .setBufferSizeInBytes(bufferSizeBytes)
            .setTransferMode(AudioTrack.MODE_STREAM)
            .build()

        val doneSignal = CompletableDeferred<Unit>()
        synchronized(trackLock) {
            activeTrack = audioTrack
            activeWaiter = doneSignal
        }

        val durationMs = ((pcm.size.toDouble() / sampleRate.toDouble()) * 1000.0).toLong().coerceAtLeast(250L)

        audioTrack.setNotificationMarkerPosition(pcm.size)
        audioTrack.setPlaybackPositionUpdateListener(object : AudioTrack.OnPlaybackPositionUpdateListener {
            override fun onMarkerReached(track: AudioTrack?) {
                doneSignal.complete(Unit)
            }

            override fun onPeriodicNotification(track: AudioTrack?) = Unit
        })

        return try {
            audioTrack.play()
            var offset = 0
            while (offset < pcm.size && !doneSignal.isCompleted) {
                val chunk = min(4096, pcm.size - offset)
                val written = audioTrack.write(pcm, offset, chunk, AudioTrack.WRITE_BLOCKING)
                if (written <= 0) break
                offset += written
            }
            withTimeoutOrNull(durationMs + 1800L) {
                doneSignal.await()
            }
            true
        } catch (t: CancellationException) {
            stop()
            throw t
        } catch (t: Throwable) {
            Log.w(TAG, "AudioTrack playback warning: ${t.message}")
            false
        } finally {
            synchronized(trackLock) {
                if (activeTrack === audioTrack) activeTrack = null
                if (activeWaiter === doneSignal) activeWaiter = null
            }
            runCatching {
                audioTrack.setPlaybackPositionUpdateListener(null)
                if (audioTrack.playState == AudioTrack.PLAYSTATE_PLAYING) {
                    audioTrack.stop()
                }
                audioTrack.release()
            }
        }
    }

    private fun extractTarBz2(archiveFile: File, destDir: File) {
        val destCanonical = destDir.canonicalPath
        BufferedInputStream(FileInputStream(archiveFile), 32 * 1024).use { bis ->
            BZip2CompressorInputStream(bis).use { bzip ->
                TarArchiveInputStream(bzip).use { tar ->
                    var entry = tar.nextEntry
                    val buffer = ByteArray(16 * 1024)
                    while (entry != null) {
                        val outFile = File(destDir, entry.name)
                        if (!outFile.canonicalPath.startsWith(destCanonical)) {
                            throw SecurityException("Tar entry outside target directory: ${entry.name}")
                        }
                        if (entry.isDirectory) {
                            outFile.mkdirs()
                        } else {
                            outFile.parentFile?.mkdirs()
                            FileOutputStream(outFile).use { fos ->
                                while (true) {
                                    val len = tar.read(buffer)
                                    if (len <= 0) break
                                    fos.write(buffer, 0, len)
                                }
                            }
                        }
                        entry = tar.nextEntry
                    }
                }
            }
        }
    }

    private data class ResolvedModelFiles(
        val onnxFile: File,
        val tokensFile: File,
        val espeakDir: File?,
        val lexiconFile: File?
    )

    private fun findModelFiles(root: File): ResolvedModelFiles? {
        if (!root.exists()) return null
        var onnx: File? = null
        var tokens: File? = null
        var espeak: File? = null
        var lexicon: File? = null

        root.walkTopDown().maxDepth(4).forEach { file ->
            when {
                file.isDirectory && file.name.equals("espeak-ng-data", ignoreCase = true) -> {
                    espeak = file
                }
                file.isFile && file.name.endsWith(".onnx", ignoreCase = true) && !file.name.contains("test", true) -> {
                    if (onnx == null || file.length() > (onnx?.length() ?: 0L)) {
                        onnx = file
                    }
                }
                file.isFile && file.name.equals("tokens.txt", ignoreCase = true) -> {
                    tokens = file
                }
                file.isFile && file.name.equals("lexicon.txt", ignoreCase = true) -> {
                    lexicon = file
                }
            }
        }

        val resolvedOnnx = onnx ?: return null
        val resolvedTokens = tokens ?: return null
        return ResolvedModelFiles(
            onnxFile = resolvedOnnx,
            tokensFile = resolvedTokens,
            espeakDir = espeak,
            lexiconFile = lexicon
        )
    }

    private fun floatArrayToPcm16(samples: FloatArray): ShortArray {
        val out = ShortArray(samples.size)
        val fadeSamples = min(48, samples.size / 6)
        for (i in samples.indices) {
            var s = samples[i].coerceIn(-1f, 1f)
            if (fadeSamples > 0) {
                if (i < fadeSamples) {
                    s *= i.toFloat() / fadeSamples.toFloat()
                } else if (i >= samples.size - fadeSamples) {
                    s *= (samples.size - 1 - i).toFloat() / fadeSamples.toFloat()
                }
            }
            out[i] = (s * 32767f).roundToInt().coerceIn(-32768, 32767).toShort()
        }
        return out
    }

    private fun selectSpeakerId(role: SpeakerRole, numSpeakers: Int): Int {
        if (numSpeakers <= 1) return 0
        // Curated spread across LibriTTS_R speaker clusters for rich character separation
        val preferredSlot = when (role) {
            SpeakerRole.NARRATOR -> 0
            SpeakerRole.ADULT_MALE -> 44
            SpeakerRole.YOUNG_MAN -> 78
            SpeakerRole.VILLAIN_MALE -> 115
            SpeakerRole.ADULT_FEMALE -> 142
            SpeakerRole.YOUNG_WOMAN -> 178
            SpeakerRole.CUTE_GIRL -> 212
            SpeakerRole.BOY -> 248
            SpeakerRole.GIRL -> 275
            SpeakerRole.ELDER -> 310
            SpeakerRole.ELDER_FEMALE -> 352
            SpeakerRole.MONSTER -> 489
            SpeakerRole.SYSTEM_AI -> 525
        }
        return preferredSlot % numSpeakers
    }

    private fun selectPitchMultiplier(
        role: SpeakerRole,
        emotion: VoiceEmotion,
        numSpeakers: Int,
        expressive: Boolean
    ): Float {
        // When single-speaker neural model is active, use mild high-quality sample-rate character inflection
        val baseRoleFactor = if (numSpeakers > 1) {
            when (role) {
                SpeakerRole.BOY, SpeakerRole.GIRL, SpeakerRole.CUTE_GIRL -> 1.07f
                SpeakerRole.MONSTER -> 0.84f
                SpeakerRole.VILLAIN_MALE -> 0.92f
                SpeakerRole.ELDER, SpeakerRole.ELDER_FEMALE -> 0.94f
                SpeakerRole.SYSTEM_AI -> 1.03f
                else -> 1.0f
            }
        } else {
            when (role) {
                SpeakerRole.NARRATOR -> 1.00f
                SpeakerRole.ADULT_MALE -> 0.92f
                SpeakerRole.YOUNG_MAN -> 0.97f
                SpeakerRole.VILLAIN_MALE -> 0.89f
                SpeakerRole.ADULT_FEMALE -> 1.09f
                SpeakerRole.YOUNG_WOMAN -> 1.12f
                SpeakerRole.CUTE_GIRL -> 1.15f
                SpeakerRole.BOY -> 1.14f
                SpeakerRole.GIRL -> 1.18f
                SpeakerRole.ELDER -> 0.89f
                SpeakerRole.ELDER_FEMALE -> 1.04f
                SpeakerRole.MONSTER -> 0.79f
                SpeakerRole.SYSTEM_AI -> 1.04f
            }
        }
        val emotionFactor = if (!expressive) 1.0f else when (emotion) {
            VoiceEmotion.EXCITED -> 1.06f
            VoiceEmotion.TRIUMPHANT -> 0.99f
            VoiceEmotion.ANGRY -> 0.95f
            VoiceEmotion.TERRIFIED -> 1.07f
            VoiceEmotion.SAD -> 0.94f
            VoiceEmotion.CRYING -> 1.03f
            VoiceEmotion.TENDER -> 1.02f
            VoiceEmotion.WHISPER -> 0.97f
            VoiceEmotion.URGENT -> 1.04f
            VoiceEmotion.SARCASTIC -> 1.01f
            VoiceEmotion.MYSTERIOUS -> 0.93f
            VoiceEmotion.NEUTRAL -> 1.00f
        }
        return (baseRoleFactor * emotionFactor).coerceIn(0.76f, 1.24f)
    }

    private fun emotionSpeedFactor(emotion: VoiceEmotion): Float = when (emotion) {
        VoiceEmotion.EXCITED -> 1.11f
        VoiceEmotion.TRIUMPHANT -> 1.04f
        VoiceEmotion.ANGRY -> 1.09f
        VoiceEmotion.TERRIFIED -> 1.16f
        VoiceEmotion.SAD -> 0.87f
        VoiceEmotion.CRYING -> 0.84f
        VoiceEmotion.TENDER -> 0.92f
        VoiceEmotion.WHISPER -> 0.86f
        VoiceEmotion.URGENT -> 1.14f
        VoiceEmotion.SARCASTIC -> 0.96f
        VoiceEmotion.MYSTERIOUS -> 0.88f
        VoiceEmotion.NEUTRAL -> 1.00f
    }

    private fun Float.format1(): String = String.format(java.util.Locale.US, "%.1f", this)

    companion object {
        private const val TAG = "AIComicSherpa"

        val AVAILABLE_PACKS: List<SherpaVoicePack> = listOf(
            SherpaVoicePack(
                id = "id_news_medium",
                title = "Indonesia Neural (News/Story)",
                languageLabel = "Bahasa Indonesia",
                approxSizeMb = 21,
                downloadUrl = "https://github.com/k2-fsa/sherpa-onnx/releases/download/tts-models/vits-piper-id_ID-news_tts-medium-int8.tar.bz2",
                speakerCountLabel = "1 Suara Neural + Pitch Casting",
                description = "Model VITS Piper resmi Bahasa Indonesia terkuantisasi int8 (~21 MB). Pelafalan Indonesia natural, bebas ejaan patah, 100% offline."
            ),
            SherpaVoicePack(
                id = "en_lessac_medium",
                title = "English Neural Studio (Lessac)",
                languageLabel = "English (US)",
                approxSizeMb = 21,
                downloadUrl = "https://github.com/k2-fsa/sherpa-onnx/releases/download/tts-models/vits-piper-en_US-lessac-medium-int8.tar.bz2",
                speakerCountLabel = "1 Suara Audiobook",
                description = "Model VITS Piper English berkelas audiobook (~21 MB) untuk komik/novel berbahasa Inggris secara offline."
            ),
            SherpaVoicePack(
                id = "en_libritts_multi",
                title = "English Multi-Cast 904 Aktor",
                languageLabel = "English (904 Speakers)",
                approxSizeMb = 23,
                downloadUrl = "https://github.com/k2-fsa/sherpa-onnx/releases/download/tts-models/vits-piper-en_US-libritts_r-medium-int8.tar.bz2",
                speakerCountLabel = "904 Aktor Berbeda",
                description = "Satu paket berisi 904 karakter berbeda (pria, wanita, anak, tetua, monster) secara otomatis berganti sesuai balon dialog!"
            )
        )
    }
}
