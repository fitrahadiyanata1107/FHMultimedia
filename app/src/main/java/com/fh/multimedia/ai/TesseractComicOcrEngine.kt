package com.fh.multimedia.ai

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.util.Log
import androidx.core.graphics.scale
import com.fh.multimedia.data.model.OcrBlockItem
import com.fh.multimedia.data.model.OcrBox
import com.fh.multimedia.data.model.OcrScript
import com.googlecode.tesseract.android.TessBaseAPI
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

data class TesseractCropResult(
    val text: String,
    val confidence: Int
)

/**
 * On-device Tesseract 5 OCR engine (via adaptech-cz/Tesseract4Android wrapping tesseract-ocr/tesseract)
 * used alongside Google ML Kit to cross-check ambiguous speech bubbles, repair misread characters
 * (e.g. 0/O, 1/I, l/I, rn/m, stylized comic caps), read dark narrator boxes, and provide backup
 * whole-page OCR coverage.
 */
class TesseractComicOcrEngine(
    private val context: Context,
    private val okHttpClient: OkHttpClient
) {
    private val tessRootDir: File by lazy { File(context.filesDir, "tesseract") }
    private val tessDataDir: File by lazy { File(tessRootDir, "tessdata") }
    private val initMutex = Mutex()
    private val ocrMutex = Mutex()
    private val downloadFailedCooldown = ConcurrentHashMap<String, Long>()

    private var tessApi: TessBaseAPI? = null
    private var loadedLangSpec: String = ""

    fun getAvailableModels(): List<String> {
        val dir = tessDataDir
        if (!dir.exists()) return emptyList()
        return dir.listFiles()
            ?.filter { it.isFile && it.name.endsWith(".traineddata") && it.length() > 120_000L }
            ?.map { it.name.removeSuffix(".traineddata") }
            ?: emptyList()
    }

    fun hasAnyCachedModel(): Boolean = getAvailableModels().isNotEmpty()

    suspend fun prewarmBasicModels() = withContext(Dispatchers.IO) {
        ensureTrainedData(listOf("eng", "ind"))
    }

    suspend fun recognizeBubbleCrop(
        originalBitmap: Bitmap,
        box: OcrBox,
        script: OcrScript,
        chapterLangHint: String?
    ): TesseractCropResult? = withContext(Dispatchers.IO) {
        // Never block active comic reading/Auto-Read on network tessdata download; use cached models immediately
        if (getAvailableModels().isEmpty()) return@withContext null
        val langs = resolveTessLanguages(script, chapterLangHint).filter { lang ->
            File(tessDataDir, "$lang.traineddata").let { it.exists() && it.length() > 120_000L }
        }.ifEmpty { getAvailableModels().take(2) }
        val readySpec = langs.joinToString("+").ifBlank { return@withContext null }

        val prepared = prepareBubbleBitmap(originalBitmap, box) ?: return@withContext null
        ocrMutex.lock()
        try {
            val api = getOrInitApi(readySpec) ?: return@withContext null
            api.setPageSegMode(TessBaseAPI.PageSegMode.PSM_SINGLE_BLOCK)
            api.setImage(prepared)
            val rawText = api.getUTF8Text()?.trim().orEmpty()
            val conf = api.meanConfidence()
            api.clear()
            if (rawText.isBlank()) null else TesseractCropResult(rawText, conf)
        } catch (t: Throwable) {
            Log.w("AIComicTessOCR", "Crop OCR error: ${t.message}")
            null
        } finally {
            ocrMutex.unlock()
            if (!prepared.isRecycled) prepared.recycle()
        }
    }

    suspend fun recognizeSliceBlocks(
        sliceBitmap: Bitmap,
        yOffset: Int,
        scale: Float,
        origW: Int,
        origH: Int,
        script: OcrScript,
        chapterLangHint: String?
    ): List<OcrBlockItem> = withContext(Dispatchers.IO) {
        val langs = resolveTessLanguages(script, chapterLangHint)
        val readySpec = ensureTessReady(langs) ?: return@withContext emptyList()
        val boosted = preprocessFullSlice(sliceBitmap)

        ocrMutex.lock()
        try {
            val api = getOrInitApi(readySpec) ?: return@withContext emptyList()
            api.setPageSegMode(TessBaseAPI.PageSegMode.PSM_AUTO)
            api.setImage(boosted)
            // Trigger recognition
            api.getUTF8Text()

            val items = mutableListOf<OcrBlockItem>()
            val iterator = api.getResultIterator()
            if (iterator != null) {
                iterator.begin()
                val level = TessBaseAPI.PageIteratorLevel.RIL_TEXTLINE
                do {
                    val txt = iterator.getUTF8Text(level)?.trim().orEmpty()
                    val conf = iterator.confidence(level)
                    val boxArr = iterator.getBoundingBox(level)
                    if (txt.isNotBlank() && conf >= 38f && boxArr != null && boxArr.size >= 4) {
                        val bLeft = boxArr[0]
                        val bTop = boxArr[1]
                        val bRight = boxArr[2]
                        val bBottom = boxArr[3]
                        val width = bRight - bLeft
                        val height = bBottom - bTop
                        if (width >= 10 && height >= 8) {
                            items += OcrBlockItem(
                                id = "tess_line_${items.size}",
                                originalText = txt,
                                box = OcrBox(
                                    left = (bLeft / scale).coerceIn(0f, origW.toFloat()),
                                    top = ((bTop + yOffset) / scale).coerceIn(0f, origH.toFloat()),
                                    right = (bRight / scale).coerceIn(0f, origW.toFloat()),
                                    bottom = ((bBottom + yOffset) / scale).coerceIn(0f, origH.toFloat())
                                ),
                                imageWidth = origW,
                                imageHeight = origH
                            )
                        }
                    }
                } while (iterator.next(level))
                iterator.delete()
            }
            api.clear()
            items
        } catch (t: Throwable) {
            Log.w("AIComicTessOCR", "Slice OCR error: ${t.message}")
            emptyList()
        } finally {
            ocrMutex.unlock()
            if (boosted !== sliceBitmap && !boosted.isRecycled) boosted.recycle()
        }
    }

    private suspend fun ensureTessReady(desiredLangs: List<String>): String? {
        val downloaded = ensureTrainedData(desiredLangs)
        if (downloaded.isNotEmpty()) {
            return downloaded.joinToString("+")
        }
        val available = getAvailableModels()
        return available.takeIf { it.isNotEmpty() }?.take(2)?.joinToString("+")
    }

    private fun getOrInitApi(langSpec: String): TessBaseAPI? {
        if (langSpec.isBlank()) return null
        if (tessApi != null && loadedLangSpec == langSpec) {
            return tessApi
        }
        return runCatching {
            tessApi?.recycle()
            tessApi = null
            val api = TessBaseAPI()
            val ok = api.init(tessRootDir.absolutePath, langSpec)
            if (ok) {
                tessApi = api
                loadedLangSpec = langSpec
                Log.i("AIComicTessOCR", "Tesseract 5 initialized with langs=$langSpec")
                api
            } else {
                api.recycle()
                null
            }
        }.onFailure {
            Log.w("AIComicTessOCR", "TessBaseAPI init failed for $langSpec: ${it.message}")
        }.getOrNull()
    }

    private suspend fun ensureTrainedData(langs: List<String>): List<String> {
        initMutex.lock()
        try {
            if (!tessDataDir.exists()) tessDataDir.mkdirs()
            val ready = mutableListOf<String>()
            for (lang in langs.distinct()) {
                val targetFile = File(tessDataDir, "$lang.traineddata")
                if (targetFile.exists() && targetFile.length() > 120_000L) {
                    ready += lang
                    continue
                }
                val lastFail = downloadFailedCooldown[lang] ?: 0L
                if (System.currentTimeMillis() - lastFail < 180_000L) {
                    continue
                }
                val fetched = downloadTessData(lang, targetFile)
                if (fetched) {
                    ready += lang
                } else {
                    downloadFailedCooldown[lang] = System.currentTimeMillis()
                }
            }
            return ready
        } finally {
            initMutex.unlock()
        }
    }

    private fun downloadTessData(lang: String, destFile: File): Boolean {
        val urls = listOf(
            "https://raw.githubusercontent.com/tesseract-ocr/tessdata_fast/main/$lang.traineddata",
            "https://cdn.jsdelivr.net/gh/tesseract-ocr/tessdata_fast@main/$lang.traineddata",
            "https://github.com/tesseract-ocr/tessdata_fast/raw/main/$lang.traineddata"
        )
        val tmpFile = File(destFile.parentFile, "$lang.traineddata.tmp")
        for (url in urls) {
            val ok = runCatching {
                val req = Request.Builder()
                    .url(url)
                    .header("User-Agent", "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36")
                    .build()
                okHttpClient.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) return@use false
                    val body = resp.body ?: return@use false
                    tmpFile.outputStream().use { out ->
                        body.byteStream().copyTo(out)
                    }
                    if (tmpFile.length() > 120_000L) {
                        if (destFile.exists()) destFile.delete()
                        tmpFile.renameTo(destFile)
                        Log.i("AIComicTessOCR", "Downloaded $lang.traineddata (${destFile.length() / 1024} KB)")
                        true
                    } else {
                        tmpFile.delete()
                        false
                    }
                }
            }.getOrDefault(false)
            if (ok) return true
        }
        tmpFile.delete()
        return false
    }

    private fun resolveTessLanguages(script: OcrScript, chapterLangHint: String?): List<String> {
        val hint = chapterLangHint?.lowercase().orEmpty()
        return when {
            script == OcrScript.JAPANESE || hint.startsWith("ja") -> listOf("jpn", "eng")
            script == OcrScript.KOREAN || hint.startsWith("ko") -> listOf("kor", "eng")
            script == OcrScript.CHINESE || hint.startsWith("zh") -> listOf("chi_sim", "eng")
            hint == "id" || hint == "ms" -> listOf("ind", "eng")
            else -> listOf("eng", "ind")
        }
    }

    private fun prepareBubbleBitmap(originalBitmap: Bitmap, box: OcrBox): Bitmap? {
        val w = originalBitmap.width
        val h = originalBitmap.height
        if (w <= 0 || h <= 0) return null

        val bw = (box.right - box.left).coerceAtLeast(12f)
        val bh = (box.bottom - box.top).coerceAtLeast(12f)
        val padX = max(10f, bw * 0.14f)
        val padY = max(10f, bh * 0.14f)

        val cropLeft = (box.left - padX).roundToInt().coerceIn(0, w - 1)
        val cropTop = (box.top - padY).roundToInt().coerceIn(0, h - 1)
        val cropRight = (box.right + padX).roundToInt().coerceIn(cropLeft + 2, w)
        val cropBottom = (box.bottom + padY).roundToInt().coerceIn(cropTop + 2, h)

        val cropW = cropRight - cropLeft
        val cropH = cropBottom - cropTop
        if (cropW < 8 || cropH < 8) return null

        val crop = Bitmap.createBitmap(originalBitmap, cropLeft, cropTop, cropW, cropH)
        val targetScale = when {
            cropH < 90 -> (180f / cropH.toFloat()).coerceIn(1.5f, 3.0f)
            cropH < 180 -> 1.8f
            else -> 1.25f
        }
        val scaledW = (cropW * targetScale).roundToInt().coerceAtLeast(24)
        val scaledH = (cropH * targetScale).roundToInt().coerceAtLeast(24)
        val scaled = if (targetScale > 1.05f) {
            crop.scale(scaledW, scaledH).also { crop.recycle() }
        } else {
            crop
        }

        // Detect white-on-black / dark bubble border and auto-invert for crisp dark text on bright white
        val needsInvert = isDarkBubbleBackground(scaled)
        val out = Bitmap.createBitmap(scaled.width, scaled.height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val paint = Paint()
        val contrast = 1.48f
        val translate = (-0.5f * contrast + 0.5f) * 255f
        val cm = ColorMatrix().apply {
            setSaturation(0f)
            if (needsInvert) {
                postConcat(
                    ColorMatrix(
                        floatArrayOf(
                            -1f, 0f, 0f, 0f, 255f,
                            0f, -1f, 0f, 0f, 255f,
                            0f, 0f, -1f, 0f, 255f,
                            0f, 0f, 0f, 1f, 0f
                        )
                    )
                )
            }
            postConcat(
                ColorMatrix(
                    floatArrayOf(
                        contrast, 0f, 0f, 0f, translate,
                        0f, contrast, 0f, 0f, translate,
                        0f, 0f, contrast, 0f, translate,
                        0f, 0f, 0f, 1f, 0f
                    )
                )
            )
        }
        paint.colorFilter = ColorMatrixColorFilter(cm)
        canvas.drawBitmap(scaled, 0f, 0f, paint)
        scaled.recycle()
        return out
    }

    private fun isDarkBubbleBackground(bmp: Bitmap): Boolean {
        val w = bmp.width
        val h = bmp.height
        if (w < 6 || h < 6) return false
        var lumSum = 0.0
        var count = 0
        val stepX = max(1, w / 8)
        val stepY = max(1, h / 8)
        for (x in 0 until w step stepX) {
            for (y in listOf(2, h - 3)) {
                val p = bmp.getPixel(x, y.coerceIn(0, h - 1))
                lumSum += 0.299 * Color.red(p) + 0.587 * Color.green(p) + 0.114 * Color.blue(p)
                count++
            }
        }
        for (y in 0 until h step stepY) {
            for (x in listOf(2, w - 3)) {
                val p = bmp.getPixel(x.coerceIn(0, w - 1), y)
                lumSum += 0.299 * Color.red(p) + 0.587 * Color.green(p) + 0.114 * Color.blue(p)
                count++
            }
        }
        val avg = if (count > 0) lumSum / count else 255.0
        return avg < 105.0
    }

    private fun preprocessFullSlice(src: Bitmap): Bitmap {
        val out = Bitmap.createBitmap(src.width, src.height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val paint = Paint()
        val contrast = 1.35f
        val translate = (-0.5f * contrast + 0.5f) * 255f
        val cm = ColorMatrix().apply {
            setSaturation(0f)
            postConcat(
                ColorMatrix(
                    floatArrayOf(
                        contrast, 0f, 0f, 0f, translate,
                        0f, contrast, 0f, 0f, translate,
                        0f, 0f, contrast, 0f, translate,
                        0f, 0f, 0f, 1f, 0f
                    )
                )
            )
        }
        paint.colorFilter = ColorMatrixColorFilter(cm)
        canvas.drawBitmap(src, 0f, 0f, paint)
        return out
    }

    fun destroy() {
        runCatching {
            tessApi?.recycle()
            tessApi = null
            loadedLangSpec = ""
        }
    }
}
