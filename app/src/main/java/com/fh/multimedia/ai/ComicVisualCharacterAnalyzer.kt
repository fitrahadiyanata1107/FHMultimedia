package com.fh.multimedia.ai

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.util.Base64
import androidx.core.graphics.scale
import com.fh.multimedia.data.model.OcrBlockItem
import com.fh.multimedia.data.model.OcrBox
import java.io.ByteArrayOutputStream
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

enum class BubbleTailDirection(val label: String) {
    LEFT_DOWN("kiri-bawah"),
    RIGHT_DOWN("kanan-bawah"),
    CENTER_DOWN("bawah"),
    LEFT("kiri"),
    RIGHT("kanan"),
    LEFT_UP("kiri-atas"),
    RIGHT_UP("kanan-atas"),
    NONE("netral")
}

data class VisualBubbleContext(
    val bubbleId: String,
    val panelIndex: Int,
    val clusterIndex: Int,
    val tailDirection: BubbleTailDirection,
    val pointedRegionSlot: String,
    val isDarkSinisterBubble: Boolean,
    val isJaggedBurst: Boolean,
    val isThoughtCloud: Boolean,
    val isRectangularCaption: Boolean,
    val femaleVisualScore: Float,
    val maleVisualScore: Float,
    val childVisualScore: Float,
    val elderVisualScore: Float,
    val monsterVisualScore: Float,
    val isCartoonFaceDetected: Boolean = false,
    val hairLengthScore: Float = 0f,
    val faceBodyEmbedding: FloatArray = FloatArray(0),
    val visualCueText: String = ""
)

/**
 * Analyzes the actual comic page Bitmap around every speech bubble using:
 * - ComicPanelSegmenter (Magi-style gutter panel segmentation & panel-constrained bubble bounds)
 * - ComicCharacterReId (comic_char_reid Face+Body embeddings + iCartoonFace/anime-character-detector face/hair geometry)
 * - Union-Find intra-page character clustering so recurring character appearances share one speaker identity!
 */
object ComicVisualCharacterAnalyzer {

    fun analyzePanelCharacters(
        bitmap: Bitmap,
        blocks: List<OcrBlockItem>,
        rightToLeft: Boolean = false
    ): List<VisualBubbleContext> {
        if (blocks.isEmpty() || bitmap.width < 16 || bitmap.height < 16) return emptyList()
        val w = bitmap.width
        val h = bitmap.height

        val (panels, _) = ComicPanelSegmenter.assignAndOrderBubblesByPanels(bitmap, blocks, rightToLeft)
        val rawContexts = mutableListOf<VisualBubbleContext>()
        val reIdObservations = mutableListOf<ReIdCharacterObservation>()

        blocks.forEach { block ->
            val bx = block.bubbleBox
            var bestPanel = panels.firstOrNull() ?: DetectedPanel(0, OcrBox(0f, 0f, w.toFloat(), h.toFloat()))
            var bestArea = -1f
            for (p in panels) {
                val iw = (min(bx.right, p.box.right) - max(bx.left, p.box.left)).coerceAtLeast(0f)
                val ih = (min(bx.bottom, p.box.bottom) - max(bx.top, p.box.top)).coerceAtLeast(0f)
                val area = iw * ih
                if (area > bestArea) {
                    bestArea = area
                    bestPanel = p
                }
            }

            val ctx = runCatching {
                analyzeSingleBubbleVisual(bitmap, w, h, block, bestPanel)
            }.getOrElse {
                Triple(
                    VisualBubbleContext(
                        bubbleId = block.id,
                        panelIndex = bestPanel.index,
                        clusterIndex = -1,
                        tailDirection = BubbleTailDirection.NONE,
                        pointedRegionSlot = "CENTER_CHAR",
                        isDarkSinisterBubble = false,
                        isJaggedBurst = false,
                        isThoughtCloud = false,
                        isRectangularCaption = !block.isEnclosedBubble,
                        femaleVisualScore = 0f,
                        maleVisualScore = 0f,
                        childVisualScore = 0f,
                        elderVisualScore = 0f,
                        monsterVisualScore = 0f,
                        visualCueText = ""
                    ),
                    ReIdCharacterObservation(
                        faceBox = bx,
                        bodyBox = bx,
                        embedding = FloatArray(36),
                        clusterIndex = -1,
                        isCartoonFaceDetected = false,
                        hairLengthScore = 0f,
                        femaleFeatureScore = 0f,
                        maleFeatureScore = 0f,
                        childFeatureScore = 0f,
                        elderFeatureScore = 0f,
                        monsterFeatureScore = 0f,
                        eyeExpressiveness = 0f
                    ),
                    0
                )
            }
            rawContexts += ctx.first
            reIdObservations += ctx.second
        }

        // Magi-inspired Union-Find clustering over dual Face+Body cosine similarity across the whole page
        val clusterLabels = ComicCharacterReId.clusterCharactersUnionFind(reIdObservations)
        return rawContexts.mapIndexed { idx, ctx ->
            val cid = clusterLabels.getOrElse(idx) { idx }
            val extra = if (ctx.visualCueText.isNotBlank()) {
                "Panel ${ctx.panelIndex + 1} • Klaster #${cid + 1}: ${ctx.visualCueText}"
            } else {
                "Panel ${ctx.panelIndex + 1} • Klaster #${cid + 1}"
            }
            ctx.copy(
                clusterIndex = cid,
                visualCueText = extra
            )
        }
    }

    private fun analyzeSingleBubbleVisual(
        bitmap: Bitmap,
        imgW: Int,
        imgH: Int,
        block: OcrBlockItem,
        panel: DetectedPanel
    ): Triple<VisualBubbleContext, ReIdCharacterObservation, Int> {
        val bx = block.bubbleBox
        val left = bx.left.roundToInt().coerceIn(0, imgW - 2)
        val top = bx.top.roundToInt().coerceIn(0, imgH - 2)
        val right = bx.right.roundToInt().coerceIn(left + 2, imgW)
        val bottom = bx.bottom.roundToInt().coerceIn(top + 2, imgH)
        val bw = (right - left).coerceAtLeast(8)
        val bh = (bottom - top).coerceAtLeast(8)

        val bgLum = luminance(block.bgColorArgb)
        val isDarkBubble = bgLum <= 55
        val aspect = bw.toFloat() / bh.toFloat()
        val isRectangularCaption = (!block.isEnclosedBubble && aspect > 2.3f) ||
            (block.originalText.trim().startsWith("[") && block.originalText.trim().endsWith("]"))

        // 1. Trace protruding speech-bubble tail toward speaking figure
        val tailDirection = detectTailDirection(bitmap, imgW, imgH, left, top, right, bottom, block.bgColorArgb)

        // 2. Check serrated/spiky starburst border variance around bubble rim
        val isJagged = detectJaggedPerimeter(bitmap, imgW, imgH, left, top, right, bottom, block.bgColorArgb)

        // 3. Soft faint/gray/tinted cloud bubble check
        val isThought = !isDarkBubble && (block.originalText.contains("(") || (bgLum in 185..238 && tailDirection == BubbleTailDirection.NONE))

        // 4. Dual Face+Body Character Re-ID & Portrait Analysis constrained inside the enclosing Panel
        val reid = ComicCharacterReId.analyzePointedCharacter(
            bitmap = bitmap,
            panelBox = panel.box,
            bubbleBox = bx,
            tailDirection = tailDirection,
            isDarkBubble = isDarkBubble
        )

        // 4. Compute Character Artwork ROI adjacent to where the bubble tail points
        val roiW = (bw * 1.55f).roundToInt().coerceIn((imgW * 0.24f).roundToInt(), (imgW * 0.50f).roundToInt())
        val roiH = (bh * 1.65f).roundToInt().coerceIn((imgH * 0.11f).roundToInt(), (imgH * 0.26f).roundToInt())
        val (roiLeft, roiTop) = when (tailDirection) {
            BubbleTailDirection.LEFT_DOWN -> (left - roiW / 2) to bottom + 6
            BubbleTailDirection.RIGHT_DOWN -> (right - roiW / 2) to bottom + 6
            BubbleTailDirection.CENTER_DOWN -> ((left + right) / 2 - roiW / 2) to bottom + 6
            BubbleTailDirection.LEFT -> (left - roiW - 8) to (top - bh / 4)
            BubbleTailDirection.RIGHT -> (right + 8) to (top - bh / 4)
            BubbleTailDirection.LEFT_UP -> (left - roiW / 2) to (top - roiH - 6)
            BubbleTailDirection.RIGHT_UP -> (right - roiW / 2) to (top - roiH - 6)
            BubbleTailDirection.NONE -> {
                // Sample flanking band toward panel interior
                val cx = (left + right) / 2
                if (cx < imgW / 2) (right + 6) to top else (left - roiW - 6) to top
            }
        }
        val pointedCenterX = (roiLeft + roiW / 2f) / imgW.toFloat()
        val pointedRegionSlot = when {
            tailDirection == BubbleTailDirection.LEFT || tailDirection == BubbleTailDirection.LEFT_DOWN || tailDirection == BubbleTailDirection.LEFT_UP ->
                if (pointedCenterX < 0.52f) "LEFT_CHAR" else "CENTER_CHAR"
            tailDirection == BubbleTailDirection.RIGHT || tailDirection == BubbleTailDirection.RIGHT_DOWN || tailDirection == BubbleTailDirection.RIGHT_UP ->
                if (pointedCenterX > 0.48f) "RIGHT_CHAR" else "CENTER_CHAR"
            pointedCenterX < 0.36f -> "LEFT_CHAR"
            pointedCenterX > 0.64f -> "RIGHT_CHAR"
            else -> "CENTER_CHAR"
        }

        val cLeft = roiLeft.coerceIn(0, max(0, imgW - 12))
        val cTop = roiTop.coerceIn(0, max(0, imgH - 12))
        val cRight = (cLeft + roiW).coerceIn(cLeft + 8, imgW)
        val cBottom = (cTop + roiH).coerceIn(cTop + 8, imgH)

        var femaleVotes = 0f
        var maleVotes = 0f
        var childVotes = 0f
        var elderVotes = 0f
        var monsterVotes = 0f
        var totalArtPixels = 0

        val stepX = max(2, (cRight - cLeft) / 18)
        val stepY = max(2, (cBottom - cTop) / 18)
        val hsv = FloatArray(3)
        var skinPixels = 0
        var pastelWarmPixels = 0
        var vibrantCutePixels = 0
        var darkCoolPixels = 0
        var silverHairPixels = 0
        var demonAuraPixels = 0

        var prevLum = -1
        var softTransitionCount = 0
        var harshContrastCount = 0

        for (y in cTop until cBottom step stepY) {
            for (x in cLeft until cRight step stepX) {
                val px = bitmap.getPixel(x, y)
                val r = Color.red(px)
                val g = Color.green(px)
                val b = Color.blue(px)
                val lum = luminance(px)

                // Skip empty white gutters / background paper
                if (lum > 244 && abs(r - g) < 10 && abs(g - b) < 10) continue
                totalArtPixels++

                Color.colorToHSV(px, hsv)
                val hue = hsv[0]
                val sat = hsv[1]
                val v = hsv[2]

                // Detect skin tone cluster in comic/manhwa palette
                val isSkin = (hue in 8f..45f) && sat in 0.10f..0.52f && v >= 0.58f && r > b
                if (isSkin) skinPixels++

                // Rose, magenta, pink, pastel violet, coral, peach accents (common in female hair/eyes/clothes)
                if ((hue >= 295f || hue <= 14f || hue in 265f..295f) && sat in 0.16f..0.78f && v >= 0.45f) {
                    pastelWarmPixels++
                }
                // Warm golden blonde / amber pastel hair highlights
                if (hue in 38f..58f && sat in 0.28f..0.75f && v >= 0.65f) {
                    pastelWarmPixels += 1
                }
                // Playful saturated sky/coral tones (youthful chibi characters)
                if (sat >= 0.62f && v >= 0.72f) {
                    vibrantCutePixels++
                }
                // Dark cool navy, charcoal, steel blue, black suit/armor
                if (v < 0.36f && (hue in 190f..255f || sat < 0.22f)) {
                    darkCoolPixels++
                }
                // Deep crimson / purple-black demonic glow
                if ((hue >= 330f || hue <= 12f) && sat >= 0.55f && v in 0.14f..0.48f) {
                    demonAuraPixels++
                }
                // Ash/silver muted hair palette
                if (sat in 0.02f..0.14f && lum in 150..215) {
                    silverHairPixels++
                }

                if (prevLum >= 0) {
                    val diff = abs(lum - prevLum)
                    if (diff in 4..28) softTransitionCount++
                    else if (diff >= 62) harshContrastCount++
                }
                prevLum = lum
            }
        }

        if (totalArtPixels >= 8) {
            val fRatio = pastelWarmPixels.toFloat() / totalArtPixels
            val mRatio = darkCoolPixels.toFloat() / totalArtPixels
            val cRatio = vibrantCutePixels.toFloat() / totalArtPixels
            val dRatio = demonAuraPixels.toFloat() / totalArtPixels
            val eRatio = silverHairPixels.toFloat() / totalArtPixels
            val skinRatio = skinPixels.toFloat() / totalArtPixels

            femaleVotes += (fRatio * 2.4f).coerceIn(0f, 0.75f)
            if (softTransitionCount > harshContrastCount * 1.1f && skinRatio > 0.08f) {
                femaleVotes += 0.16f
            }
            maleVotes += (mRatio * 1.9f).coerceIn(0f, 0.70f)
            if (harshContrastCount > softTransitionCount && fRatio < 0.12f) {
                maleVotes += 0.14f
            }
            childVotes += (cRatio * 1.6f).coerceIn(0f, 0.55f)
            elderVotes += (eRatio * 1.5f).coerceIn(0f, 0.45f)
            monsterVotes += (dRatio * 2.2f).coerceIn(0f, 0.70f)
        }

        if (isDarkBubble) monsterVotes = (monsterVotes + 0.35f).coerceAtMost(1f)
        if (isJagged && isDarkBubble) monsterVotes = (monsterVotes + 0.22f).coerceAtMost(1f)

        val femaleScore = ((femaleVotes * 0.45f) + (reid.femaleFeatureScore * 0.55f)).coerceIn(0f, 1f)
        val maleScore = ((maleVotes * 0.45f) + (reid.maleFeatureScore * 0.55f)).coerceIn(0f, 1f)
        val childScore = max(childVotes, reid.childFeatureScore).coerceIn(0f, 1f)
        val elderScore = max(elderVotes, reid.elderFeatureScore).coerceIn(0f, 1f)
        val monsterScore = max(monsterVotes, reid.monsterFeatureScore).coerceIn(0f, 1f)

        val cue = buildString {
            if (isDarkBubble) append("balon gelap ")
            if (isJagged) append("ekspresi meledak ")
            when {
                isRectangularCaption -> append("kotak narasi/sistem")
                monsterScore >= 0.45f -> append("aura monster/antagonis (${tailDirection.label})")
                femaleScore >= maleScore + 0.12f -> {
                    append("figur perempuan")
                    if (reid.hairLengthScore >= 0.34f) append(" rambut panjang")
                    append(" (${tailDirection.label})")
                }
                maleScore >= femaleScore + 0.12f -> append("figur pria (${tailDirection.label})")
                tailDirection != BubbleTailDirection.NONE -> append("ekor balon ke ${tailDirection.label}")
                else -> append("panel adegan")
            }
        }.trim()

        val ctx = VisualBubbleContext(
            bubbleId = block.id,
            panelIndex = panel.index,
            clusterIndex = -1,
            tailDirection = tailDirection,
            pointedRegionSlot = pointedRegionSlot,
            isDarkSinisterBubble = isDarkBubble,
            isJaggedBurst = isJagged,
            isThoughtCloud = isThought,
            isRectangularCaption = isRectangularCaption,
            femaleVisualScore = femaleScore,
            maleVisualScore = maleScore,
            childVisualScore = childScore,
            elderVisualScore = elderScore,
            monsterVisualScore = monsterScore,
            isCartoonFaceDetected = reid.isCartoonFaceDetected,
            hairLengthScore = reid.hairLengthScore,
            faceBodyEmbedding = reid.embedding,
            visualCueText = cue
        )
        return Triple(ctx, reid, panel.index)
    }

    private fun detectTailDirection(
        bitmap: Bitmap,
        imgW: Int,
        imgH: Int,
        left: Int,
        top: Int,
        right: Int,
        bottom: Int,
        bgColor: Int
    ): BubbleTailDirection {
        val bw = (right - left).coerceAtLeast(8)
        val midX = (left + right) / 2

        fun countMatchRow(y: Int, xStart: Int, xEnd: Int): Int {
            if (y !in 0 until imgH) return 0
            val a = xStart.coerceIn(0, imgW - 1)
            val b = xEnd.coerceIn(a, imgW - 1)
            val step = max(2, (b - a) / 10)
            var count = 0
            for (x in a..b step step) {
                if (colorDistance(bitmap.getPixel(x, y), bgColor) <= 46) count++
            }
            return count
        }

        val yBot1 = min(imgH - 1, bottom + 10)
        val yBot2 = min(imgH - 1, bottom + 28)
        val yBot3 = min(imgH - 1, bottom + 42)
        val downLeft = countMatchRow(yBot1, left, left + bw / 3) + countMatchRow(yBot2, left, left + bw / 3) + countMatchRow(yBot3, left, left + bw / 3)
        val downCenter = countMatchRow(yBot1, midX - bw / 6, midX + bw / 6) + countMatchRow(yBot2, midX - bw / 6, midX + bw / 6)
        val downRight = countMatchRow(yBot1, right - bw / 3, right) + countMatchRow(yBot2, right - bw / 3, right) + countMatchRow(yBot3, right - bw / 3, right)

        fun countMatchCol(x: Int, yStart: Int, yEnd: Int): Int {
            if (x !in 0 until imgW) return 0
            val a = yStart.coerceIn(0, imgH - 1)
            val b = yEnd.coerceIn(a, imgH - 1)
            val step = max(2, (b - a) / 8)
            var count = 0
            for (y in a..b step step) {
                if (colorDistance(bitmap.getPixel(x, y), bgColor) <= 46) count++
            }
            return count
        }

        val sideLeft = countMatchCol(max(0, left - 12), top, bottom) + countMatchCol(max(0, left - 26), top, bottom)
        val sideRight = countMatchCol(min(imgW - 1, right + 12), top, bottom) + countMatchCol(min(imgW - 1, right + 26), top, bottom)

        val yTop1 = max(0, top - 14)
        val upLeft = countMatchRow(yTop1, left, left + bw / 3)
        val upRight = countMatchRow(yTop1, right - bw / 3, right)

        val best = maxOf(downLeft, downCenter, downRight, sideLeft, sideRight, upLeft, upRight)
        if (best < 2) return BubbleTailDirection.NONE
        return when (best) {
            downLeft -> BubbleTailDirection.LEFT_DOWN
            downRight -> BubbleTailDirection.RIGHT_DOWN
            downCenter -> BubbleTailDirection.CENTER_DOWN
            sideLeft -> BubbleTailDirection.LEFT
            sideRight -> BubbleTailDirection.RIGHT
            upLeft -> BubbleTailDirection.LEFT_UP
            upRight -> BubbleTailDirection.RIGHT_UP
            else -> BubbleTailDirection.NONE
        }
    }

    private fun detectJaggedPerimeter(
        bitmap: Bitmap,
        imgW: Int,
        imgH: Int,
        left: Int,
        top: Int,
        right: Int,
        bottom: Int,
        bgColor: Int
    ): Boolean {
        val sampleY = ((top + bottom) / 2).coerceIn(0, imgH - 1)
        val xStart = max(0, left - 20)
        val xEnd = min(imgW - 1, left + 8)
        var transitions = 0
        var prevMatch = false
        for (x in xStart..xEnd step 2) {
            val match = colorDistance(bitmap.getPixel(x, sampleY), bgColor) <= 50
            if (x > xStart && match != prevMatch) transitions++
            prevMatch = match
        }
        return transitions >= 4
    }

    /**
     * Produces a compact Base64-encoded JPEG with numbered bubble tags [0], [1], ...
     * so cloud Vision LLMs can see exact panel artwork + speaker bubbles simultaneously.
     */
    fun buildAnnotatedPageJpegBase64(original: Bitmap, blocks: List<OcrBlockItem>): String? {
        if (original.width <= 0 || original.height <= 0 || blocks.isEmpty()) return null
        return runCatching {
            val maxW = 920f
            val maxH = 1480f
            val scale = min(1.0f, min(maxW / original.width, maxH / original.height))
            val w = (original.width * scale).roundToInt().coerceAtLeast(120)
            val h = (original.height * scale).roundToInt().coerceAtLeast(120)

            val annotated = original.scale(w, h).copy(Bitmap.Config.ARGB_8888, true)
            val canvas = Canvas(annotated)
            val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = 3f
                color = Color.rgb(34, 211, 238)
            }
            val pillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.FILL
                color = Color.rgb(124, 58, 237)
            }
            val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                textSize = 20f
                typeface = Typeface.DEFAULT_BOLD
            }

            blocks.forEachIndexed { idx, b ->
                val sx = w.toFloat() / b.imageWidth.coerceAtLeast(1)
                val sy = h.toFloat() / b.imageHeight.coerceAtLeast(1)
                val rect = RectF(
                    (b.bubbleBox.left * sx).coerceIn(0f, w.toFloat()),
                    (b.bubbleBox.top * sy).coerceIn(0f, h.toFloat()),
                    (b.bubbleBox.right * sx).coerceIn(0f, w.toFloat()),
                    (b.bubbleBox.bottom * sy).coerceIn(0f, h.toFloat())
                )
                canvas.drawRoundRect(rect, 8f, 8f, strokePaint)
                val tag = "[$idx]"
                val tagW = labelPaint.measureText(tag) + 12f
                val tagLeft = rect.left.coerceIn(0f, (w - tagW).coerceAtLeast(0f))
                val tagTop = (rect.top - 24f).coerceIn(0f, (h - 26f).coerceAtLeast(0f))
                canvas.drawRoundRect(RectF(tagLeft, tagTop, tagLeft + tagW, tagTop + 24f), 6f, 6f, pillPaint)
                canvas.drawText(tag, tagLeft + 6f, tagTop + 18f, labelPaint)
            }

            val baos = ByteArrayOutputStream()
            annotated.compress(Bitmap.CompressFormat.JPEG, 76, baos)
            annotated.recycle()
            Base64.encodeToString(baos.toByteArray(), Base64.NO_WRAP)
        }.getOrNull()
    }

    private fun luminance(color: Int): Int {
        return (299 * Color.red(color) + 587 * Color.green(color) + 114 * Color.blue(color)) / 1000
    }

    private fun colorDistance(c1: Int, c2: Int): Int {
        return abs(Color.red(c1) - Color.red(c2)) +
            abs(Color.green(c1) - Color.green(c2)) +
            abs(Color.blue(c1) - Color.blue(c2))
    }
}
