package com.fh.multimedia.ai

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.graphics.drawable.BitmapDrawable
import androidx.core.graphics.scale
import coil.ImageLoader
import coil.request.ImageRequest
import coil.request.SuccessResult
import coil.size.Size
import com.fh.multimedia.data.model.OcrBlockItem
import com.fh.multimedia.data.model.OcrBox
import com.fh.multimedia.data.model.OcrScript
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.TextRecognizer
import com.google.mlkit.vision.text.chinese.ChineseTextRecognizerOptions
import com.google.mlkit.vision.text.japanese.JapaneseTextRecognizerOptions
import com.google.mlkit.vision.text.korean.KoreanTextRecognizerOptions
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Multi-engine, tiled on-device AI OCR engine combining Google ML Kit (4 scripts)
 * with Tesseract 5 (github.com/tesseract-ocr/tesseract via Tesseract4Android) +
 * bubble-crop adaptive verification and dark-panel inversion passes.
 */
class ComicOcrEngine(
    private val context: Context,
    private val imageLoader: ImageLoader,
    private val okHttpClient: OkHttpClient
) {
    private val tesseractEngine = TesseractComicOcrEngine(context, okHttpClient)

    suspend fun prewarmEngines() {
        tesseractEngine.prewarmBasicModels()
    }

    fun releaseHeavyMemory() {
        tesseractEngine.destroy()
    }

    private val latinRecognizer: TextRecognizer by lazy {
        TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
    }
    private val japaneseRecognizer: TextRecognizer by lazy {
        TextRecognition.getClient(JapaneseTextRecognizerOptions.Builder().build())
    }
    private val koreanRecognizer: TextRecognizer by lazy {
        TextRecognition.getClient(KoreanTextRecognizerOptions.Builder().build())
    }
    private val chineseRecognizer: TextRecognizer by lazy {
        TextRecognition.getClient(ChineseTextRecognizerOptions.Builder().build())
    }

    suspend fun recognizeFromUrl(
        imageUrl: String,
        script: OcrScript,
        chapterLangHint: String? = null,
        useTesseract: Boolean = true
    ): Result<List<OcrBlockItem>> = recognizeFromUrlWithBitmap(
        imageUrl = imageUrl,
        script = script,
        chapterLangHint = chapterLangHint,
        useTesseract = useTesseract
    ).map { it.first }

    suspend fun recognizeFromUrlWithBitmap(
        imageUrl: String,
        script: OcrScript,
        chapterLangHint: String? = null,
        useTesseract: Boolean = true
    ): Result<Pair<List<OcrBlockItem>, Bitmap?>> = withContext(Dispatchers.IO) {
        runCatching {
            val bitmap = loadFullBitmap(imageUrl) ?: error("Unable to load page image for OCR")
            val blocks = recognizeBitmap(bitmap, script, chapterLangHint, useTesseract)
            blocks to bitmap
        }
    }

    suspend fun renderTranslatedBitmap(
        imageUrl: String,
        blocks: List<OcrBlockItem>
    ): Bitmap? = withContext(Dispatchers.Default) {
        if (blocks.isEmpty()) return@withContext null
        val bitmap = loadFullBitmap(imageUrl) ?: return@withContext null
        runCatching {
            InPageTranslationRenderer.renderTranslatedPage(bitmap, blocks)
        }.getOrNull()
    }

    suspend fun recognizeBitmap(
        originalBitmap: Bitmap,
        script: OcrScript,
        chapterLangHint: String? = null,
        useTesseract: Boolean = true
    ): List<OcrBlockItem> = withContext(Dispatchers.Default) {
        val origW = originalBitmap.width
        val origH = originalBitmap.height
        if (origW <= 0 || origH <= 0) return@withContext emptyList()

        // Moderate upscale on narrow images so speech bubbles stay crisp without heavy heap spikes
        val scale = if (origW < 950) (1060f / origW).coerceAtMost(1.65f) else 1.0f
        val workBitmap = if (scale > 1.05f) {
            originalBitmap.scale(
                (origW * scale).roundToInt(),
                (origH * scale).roundToInt(),
            )
        } else {
            originalBitmap
        }

        val resolvedScript = if (script == OcrScript.AUTO) {
            inferScriptFromLang(chapterLangHint)
        } else {
            script
        }
        val primaryRecognizer = recognizerFor(resolvedScript)
        val isMangaRtl = resolvedScript == OcrScript.JAPANESE

        var rawBlocks = runTiledRecognition(
            workBitmap = workBitmap,
            origW = origW,
            origH = origH,
            scale = scale,
            recognizer = primaryRecognizer
        )

        // Fallback 1: If non-Latin script yielded nothing, try Latin (e.g. Indonesian/English scanlation)
        if (rawBlocks.isEmpty() && resolvedScript != OcrScript.LATIN) {
            rawBlocks = runTiledRecognition(
                workBitmap = workBitmap,
                origW = origW,
                origH = origH,
                scale = scale,
                recognizer = latinRecognizer
            )
        }

        // Fallback 2: High-contrast grayscale pass if sparse
        if (rawBlocks.size <= 1) {
            val boosted = enhanceContrastGrayscale(workBitmap)
            val boostedBlocks = runTiledRecognition(
                workBitmap = boosted,
                origW = origW,
                origH = origH,
                scale = scale,
                recognizer = latinRecognizer
            )
            if (boosted !== workBitmap) boosted.recycle()
            if (boostedBlocks.isNotEmpty()) {
                rawBlocks = mergeDistinctRawBlocks(rawBlocks, boostedBlocks)
            }
        }

        // Fallback 3: Inverted monochrome pass (white text inside black scream / narrator boxes)
        if (rawBlocks.size <= 1) {
            val inverted = enhanceInvertedGrayscale(workBitmap)
            val invertedBlocks = runTiledRecognition(
                workBitmap = inverted,
                origW = origW,
                origH = origH,
                scale = scale,
                recognizer = latinRecognizer
            )
            if (inverted !== workBitmap) inverted.recycle()
            if (invertedBlocks.isNotEmpty()) {
                rawBlocks = mergeDistinctRawBlocks(rawBlocks, invertedBlocks)
            }
        }

        // Fallback 4: Tesseract 5 (tesseract-ocr) whole-page scan if ML Kit yielded few/no bubbles
        if (useTesseract && rawBlocks.size <= 2) {
            val tessBlocks = runTesseractSliceSupplement(
                workBitmap = workBitmap,
                origW = origW,
                origH = origH,
                scale = scale,
                script = resolvedScript,
                chapterLangHint = chapterLangHint
            )
            if (tessBlocks.isNotEmpty()) {
                rawBlocks = mergeDistinctRawBlocks(rawBlocks, tessBlocks)
            }
        }

        if (workBitmap !== originalBitmap) {
            workBitmap.recycle()
        }

        val normalized = DialogueNormalizer.processBlocks(rawBlocks, rightToLeft = isMangaRtl)
        val interiorAnalyzed = BubbleInteriorAnalyzer.analyzeBubbles(originalBitmap, normalized)
        val consolidated = DialogueNormalizer.consolidateSameBalloonBlocks(interiorAnalyzed, rightToLeft = isMangaRtl)
        // Cross-check ambiguous/stylized/noisy bubbles directly using Tesseract 5 bubble crops when active
        val tessCrossChecked = if (useTesseract) {
            crossVerifyBubblesWithTesseract(
                originalBitmap = originalBitmap,
                bubbles = consolidated,
                script = resolvedScript,
                chapterLangHint = chapterLangHint
            )
        } else {
            consolidated
        }
        // Re-order bubbles strictly panel-by-panel via Magi DAG/Gutter segmentation
        val (_, panelOrdered) = ComicPanelSegmenter.assignAndOrderBubblesByPanels(originalBitmap, tessCrossChecked, isMangaRtl)
        val analyzed = panelOrdered.mapIndexed { idx, (blk, _) -> blk.copy(id = "bubble_$idx") }
        analyzed.firstOrNull()?.let { first ->
            android.util.Log.i(
                "AIComicOcrDiag",
                "Multi-OCR page orig=${origW}x${origH} workScale=$scale count=${analyzed.size} tessModels=${tesseractEngine.getAvailableModels()} firstText='${first.originalText.take(28)}'"
            )
        }
        analyzed
    }

    private suspend fun runTesseractSliceSupplement(
        workBitmap: Bitmap,
        origW: Int,
        origH: Int,
        scale: Float,
        script: OcrScript,
        chapterLangHint: String?
    ): List<OcrBlockItem> {
        val sliceHeight = 1400
        val overlap = 160
        val totalH = workBitmap.height
        val totalW = workBitmap.width
        if (totalH <= sliceHeight + 160) {
            return tesseractEngine.recognizeSliceBlocks(
                sliceBitmap = workBitmap,
                yOffset = 0,
                scale = scale,
                origW = origW,
                origH = origH,
                script = script,
                chapterLangHint = chapterLangHint
            )
        }
        val out = mutableListOf<OcrBlockItem>()
        var y = 0
        while (y < totalH) {
            val h = min(sliceHeight, totalH - y)
            val slice = Bitmap.createBitmap(workBitmap, 0, y, totalW, h)
            try {
                out += tesseractEngine.recognizeSliceBlocks(
                    sliceBitmap = slice,
                    yOffset = y,
                    scale = scale,
                    origW = origW,
                    origH = origH,
                    script = script,
                    chapterLangHint = chapterLangHint
                )
            } finally {
                slice.recycle()
            }
            if (y + sliceHeight >= totalH) break
            y += (sliceHeight - overlap)
        }
        return deduplicateOverlappingBlocks(out)
    }

    private suspend fun crossVerifyBubblesWithTesseract(
        originalBitmap: Bitmap,
        bubbles: List<OcrBlockItem>,
        script: OcrScript,
        chapterLangHint: String?
    ): List<OcrBlockItem> {
        if (bubbles.isEmpty() || !tesseractEngine.hasAnyCachedModel()) return bubbles
        val out = bubbles.toMutableList()
        var improvedCount = 0
        var checks = 0
        for (idx in out.indices) {
            if (checks >= 4) break
            val blk = out[idx]
            val mlText = blk.originalText.trim()
            if (mlText.isEmpty()) continue
            val suspicious = isSuspiciousOcrText(mlText)
            if (!suspicious && checks >= 2) continue
            checks++
            val tess = tesseractEngine.recognizeBubbleCrop(
                originalBitmap = originalBitmap,
                box = blk.box,
                script = script,
                chapterLangHint = chapterLangHint
            ) ?: continue
            val cleanTess = tess.text
                .replace("\r", " ")
                .replace(Regex("-\\s*\\n\\s*"), "")
                .replace(Regex("\\s+"), " ")
                .trim()
            if (cleanTess.length < 2) continue

            val mlScore = scoreOcrPlausibility(mlText)
            val tessScore = scoreOcrPlausibility(cleanTess) + ((tess.confidence - 65) * 0.06f)
            if (tessScore > mlScore + 0.35f) {
                out[idx] = blk.copy(originalText = cleanTess)
                improvedCount++
            }
        }
        if (improvedCount > 0) {
            android.util.Log.i("AIComicOcrDiag", "Tesseract 5 repaired $improvedCount/$checks bubbles on page")
        }
        return out
    }

    private fun isSuspiciousOcrText(text: String): Boolean {
        if (text.length <= 4) return true
        if (Regex("[A-Za-z][015|@$][A-Za-z]|[015|@$][A-Za-z]{2,}").containsMatchIn(text)) return true
        if (text.count { it in "|_~`^[]{}•" } >= 1) return true
        val letters = text.count { it.isLetter() }
        val digits = text.count { it.isDigit() }
        if (digits > letters && digits >= 2) return true
        val vowelCount = text.count { it.lowercaseChar() in "aeiou" }
        val latinLetters = text.count { it in 'A'..'Z' || it in 'a'..'z' }
        if (latinLetters >= 5 && vowelCount.toFloat() / latinLetters.toFloat() < 0.18f) return true
        return false
    }

    private fun scoreOcrPlausibility(text: String): Float {
        if (text.isBlank()) return -10f
        var score = 0f
        val len = text.length.coerceAtLeast(1)
        val letters = text.count { it.isLetter() }
        val spaces = text.count { it == ' ' }
        val junk = text.count { !it.isLetterOrDigit() && !it.isWhitespace() && it !in ".,!?'-:;\"" }
        val midDigits = Regex("[A-Za-z][015][A-Za-z]").findAll(text).count()

        score += (letters.toFloat() / len) * 6.0f
        score -= junk * 1.4f
        score -= midDigits * 2.2f

        val latinLetters = text.count { it in 'A'..'Z' || it in 'a'..'z' }
        if (latinLetters >= 4) {
            val vowels = text.count { it.lowercaseChar() in "aeiou" }
            val ratio = vowels.toFloat() / latinLetters.toFloat()
            score += if (ratio in 0.24f..0.58f) 2.2f else -1.2f
        }
        val words = text.split(Regex("\\s+")).filter { it.isNotEmpty() }
        if (words.size >= 2 && spaces > 0) score += 1.0f
        if (words.count { it.length == 1 && it[0] !in "IiaAuUoO" } > words.size / 2) {
            score -= 2.0f
        }
        return score
    }

    private fun mergeDistinctRawBlocks(
        primary: List<OcrBlockItem>,
        extra: List<OcrBlockItem>
    ): List<OcrBlockItem> {
        if (primary.isEmpty()) return extra
        if (extra.isEmpty()) return primary
        val merged = primary.toMutableList()
        for (cand in extra) {
            val overlaps = merged.any { computeIoU(it.box, cand.box) > 0.35f }
            if (!overlaps) merged += cand
        }
        return merged
    }

    private suspend fun runTiledRecognition(
        workBitmap: Bitmap,
        origW: Int,
        origH: Int,
        scale: Float,
        recognizer: TextRecognizer
    ): List<OcrBlockItem> = coroutineScope {
        val sliceHeight = 1350
        val overlap = 180
        val totalH = workBitmap.height
        val totalW = workBitmap.width

        if (totalH <= sliceHeight + 200) {
            return@coroutineScope recognizeSlice(
                slice = workBitmap,
                yOffset = 0,
                scale = scale,
                origW = origW,
                origH = origH,
                recognizer = recognizer
            )
        }

        val yStarts = mutableListOf<Int>()
        var y = 0
        while (y < totalH) {
            yStarts += y
            if (y + sliceHeight >= totalH) break
            y += (sliceHeight - overlap)
        }

        val sliceResults = yStarts.map { startY ->
            async(Dispatchers.Default) {
                val h = min(sliceHeight, totalH - startY)
                val slice = Bitmap.createBitmap(workBitmap, 0, startY, totalW, h)
                try {
                    recognizeSlice(
                        slice = slice,
                        yOffset = startY,
                        scale = scale,
                        origW = origW,
                        origH = origH,
                        recognizer = recognizer
                    )
                } finally {
                    slice.recycle()
                }
            }
        }.awaitAll().flatten()

        deduplicateOverlappingBlocks(sliceResults)
    }

    private suspend fun recognizeSlice(
        slice: Bitmap,
        yOffset: Int,
        scale: Float,
        origW: Int,
        origH: Int,
        recognizer: TextRecognizer
    ): List<OcrBlockItem> {
        val inputImage = InputImage.fromBitmap(slice, 0)
        val visionText = recognizer.process(inputImage).await()

        val items = mutableListOf<OcrBlockItem>()
        for (block in visionText.textBlocks) {
            // Use individual lines so DialogueNormalizer can accurately merge speech bubbles
            val lines = block.lines.ifEmpty { null }
            if (lines != null) {
                for (line in lines) {
                    val rect = line.boundingBox ?: continue
                    val txt = line.text.trim()
                    if (txt.isEmpty()) continue
                    items += OcrBlockItem(
                        id = "line_${items.size}",
                        originalText = txt,
                        box = OcrBox(
                            left = (rect.left / scale).coerceIn(0f, origW.toFloat()),
                            top = ((rect.top + yOffset) / scale).coerceIn(0f, origH.toFloat()),
                            right = (rect.right / scale).coerceIn(0f, origW.toFloat()),
                            bottom = ((rect.bottom + yOffset) / scale).coerceIn(0f, origH.toFloat())
                        ),
                        imageWidth = origW,
                        imageHeight = origH
                    )
                }
            } else {
                val rect = block.boundingBox ?: continue
                val txt = block.text.trim()
                if (txt.isEmpty()) continue
                items += OcrBlockItem(
                    id = "blk_${items.size}",
                    originalText = txt,
                    box = OcrBox(
                        left = (rect.left / scale).coerceIn(0f, origW.toFloat()),
                        top = ((rect.top + yOffset) / scale).coerceIn(0f, origH.toFloat()),
                        right = (rect.right / scale).coerceIn(0f, origW.toFloat()),
                        bottom = ((rect.bottom + yOffset) / scale).coerceIn(0f, origH.toFloat())
                    ),
                    imageWidth = origW,
                    imageHeight = origH
                )
            }
        }
        return items
    }

    private fun deduplicateOverlappingBlocks(blocks: List<OcrBlockItem>): List<OcrBlockItem> {
        if (blocks.size <= 1) return blocks
        val result = mutableListOf<OcrBlockItem>()
        for (cand in blocks) {
            val duplicate = result.any { existing ->
                val iou = computeIoU(existing.box, cand.box)
                iou > 0.45f || (iou > 0.2f && existing.originalText.equals(cand.originalText, ignoreCase = true))
            }
            if (!duplicate) {
                result += cand
            }
        }
        return result
    }

    private fun computeIoU(a: OcrBox, b: OcrBox): Float {
        val interLeft = max(a.left, b.left)
        val interTop = max(a.top, b.top)
        val interRight = min(a.right, b.right)
        val interBottom = min(a.bottom, b.bottom)
        val interW = (interRight - interLeft).coerceAtLeast(0f)
        val interH = (interBottom - interTop).coerceAtLeast(0f)
        val interArea = interW * interH
        if (interArea <= 0f) return 0f
        val areaA = ((a.right - a.left) * (a.bottom - a.top)).coerceAtLeast(1f)
        val areaB = ((b.right - b.left) * (b.bottom - b.top)).coerceAtLeast(1f)
        return interArea / (areaA + areaB - interArea)
    }

    private fun enhanceContrastGrayscale(src: Bitmap): Bitmap {
        val out = Bitmap.createBitmap(src.width, src.height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val paint = Paint()
        val contrast = 1.45f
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

    private fun enhanceInvertedGrayscale(src: Bitmap): Bitmap {
        val out = Bitmap.createBitmap(src.width, src.height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val paint = Paint()
        val contrast = 1.45f
        val translate = (-0.5f * contrast + 0.5f) * 255f
        val cm = ColorMatrix().apply {
            setSaturation(0f)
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

    private fun recognizerFor(script: OcrScript): TextRecognizer = when (script) {
        OcrScript.JAPANESE -> japaneseRecognizer
        OcrScript.KOREAN -> koreanRecognizer
        OcrScript.CHINESE -> chineseRecognizer
        OcrScript.LATIN, OcrScript.AUTO -> latinRecognizer
    }

    private fun inferScriptFromLang(lang: String?): OcrScript {
        return when (lang?.lowercase()) {
            "ja", "ja-ro" -> OcrScript.JAPANESE
            "ko" -> OcrScript.KOREAN
            "zh", "zh-hk", "zh-cn", "zh-tw" -> OcrScript.CHINESE
            else -> OcrScript.LATIN
        }
    }

    suspend fun loadPageBitmap(url: String): Bitmap? = withContext(Dispatchers.IO) {
        loadFullBitmap(url)
    }

    private suspend fun loadFullBitmap(url: String): Bitmap? {
        val request = ImageRequest.Builder(context)
            .data(url)
            .size(Size.ORIGINAL)
            .allowHardware(false)
            .build()
        val result = imageLoader.execute(request)
        if (result is SuccessResult) {
            val bmp = (result.drawable as? BitmapDrawable)?.bitmap
            if (bmp != null) return bmp
        }

        // Direct OkHttp fallback if Coil cache failed
        return runCatching {
            val req = Request.Builder().url(url).build()
            okHttpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use null
                resp.body?.byteStream()?.use { stream ->
                    BitmapFactory.decodeStream(stream)
                }
            }
        }.getOrNull()
    }
}
