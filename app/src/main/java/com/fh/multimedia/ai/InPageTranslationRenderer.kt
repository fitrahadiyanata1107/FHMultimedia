package com.fh.multimedia.ai

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import com.fh.multimedia.data.model.OcrBlockItem
import com.fh.multimedia.data.model.SpeakerRole
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Combines:
 * - Panelglass (TextEraser + BalloonFit + RegionRenderer): flood-fill paper detection inside speech balloons,
 *   pixel-accurate glyph erasure preserving black balloon borders, halo-outlined free-text typography.
 * - Kites (AutoBalloonTypesetter): whole-word longest-run fitting so words never wrap letter-by-letter.
 * - Manga_Comic_Colorization_and_Translation_v1 (beyaz_kare_olustur): crisp clean interior fill + centered comic lettering.
 *
 * Uses a two-pass pipeline:
 * Pass 1: Flood-erase all foreign ink glyphs inside enclosed balloons in `outPixels`, then commit `out.setPixels(...)` ONCE.
 * Pass 2: Draw all fallback masks and centered typeset translations onto `Canvas(out)` so earlier bubbles are never overwritten.
 */
object InPageTranslationRenderer {

    private data class FittedTextLayout(
        val layout: StaticLayout,
        val fontSize: Float
    )

    private data class PreparedBubble(
        val block: OcrBlockItem,
        val translated: String,
        val origRect: Rect,
        val placementRect: Rect,
        val bgColor: Int,
        val erasedWithFlood: Boolean
    )

    fun renderTranslatedPage(
        sourceBitmap: Bitmap,
        blocks: List<OcrBlockItem>
    ): Bitmap {
        val w = sourceBitmap.width
        val h = sourceBitmap.height
        val out = sourceBitmap.copy(Bitmap.Config.ARGB_8888, true)
        if (w <= 0 || h <= 0 || blocks.isEmpty()) return out

        val srcPixels = IntArray(w * h)
        sourceBitmap.getPixels(srcPixels, 0, w, 0, 0, w, h)
        val outPixels = srcPixels.copyOf()

        val scaleX = w.toFloat() / (blocks.first().imageWidth.takeIf { it > 0 } ?: w)
        val scaleY = h.toFloat() / (blocks.first().imageHeight.takeIf { it > 0 } ?: h)

        // ==================== PASS 1: Erase ink pixels & measure safe balloon paper ====================
        val prepared = ArrayList<PreparedBubble>(blocks.size)
        var anyFloodErased = false

        for (block in blocks) {
            val translated = block.translatedText.ifBlank { block.originalText }.trim()
            if (translated.isEmpty()) continue

            val origRect = Rect(
                (block.box.left * scaleX).roundToInt().coerceIn(0, w - 1),
                (block.box.top * scaleY).roundToInt().coerceIn(0, h - 1),
                (block.box.right * scaleX).roundToInt().coerceIn(1, w),
                (block.box.bottom * scaleY).roundToInt().coerceIn(1, h)
            )
            val bubbleRect = Rect(
                min(origRect.left, (block.bubbleBox.left * scaleX).roundToInt()).coerceIn(0, w - 1),
                min(origRect.top, (block.bubbleBox.top * scaleY).roundToInt()).coerceIn(0, h - 1),
                max(origRect.right, (block.bubbleBox.right * scaleX).roundToInt()).coerceIn(1, w),
                max(origRect.bottom, (block.bubbleBox.bottom * scaleY).roundToInt()).coerceIn(1, h)
            )
            if (origRect.width() < 6 || origRect.height() < 6) continue

            val bgColor = block.bgColorArgb or 0xFF000000.toInt()
            val bgLum = luminance(bgColor)
            val isFlatBalloonPaper = block.isEnclosedBubble && (bgLum >= 185 || bgLum <= 65)

            var erasedWithFlood = false
            var placementRect = bubbleRect

            if (isFlatBalloonPaper) {
                val pad = max(8, (origRect.height() * 0.14f).roundToInt())
                val cropRect = Rect(
                    (bubbleRect.left - pad).coerceAtLeast(0),
                    (bubbleRect.top - pad).coerceAtLeast(0),
                    (bubbleRect.right + pad).coerceAtMost(w),
                    (bubbleRect.bottom + pad).coerceAtMost(h)
                )
                val balloonInterior = findBalloonPaperBox(
                    srcPixels = srcPixels,
                    imgW = w,
                    imgH = h,
                    crop = cropRect,
                    origRect = origRect,
                    bgColor = bgColor
                )
                erasedWithFlood = eraseGlyphsInsidePaper(
                    outPixels = outPixels,
                    imgW = w,
                    crop = cropRect,
                    origRect = origRect,
                    bgColor = bgColor
                )
                if (erasedWithFlood) anyFloodErased = true
                if (balloonInterior != null && balloonInterior.width() >= 24 && balloonInterior.height() >= 18) {
                    placementRect = balloonInterior
                }
            }

            prepared += PreparedBubble(
                block = block,
                translated = translated,
                origRect = origRect,
                placementRect = placementRect,
                bgColor = bgColor,
                erasedWithFlood = erasedWithFlood
            )
        }

        // Commit ALL erased balloon pixels at once before any Canvas drawing!
        if (anyFloodErased) {
            out.setPixels(outPixels, 0, w, 0, 0, w, h)
        }

        // ==================== PASS 2: Mask non-flood regions & typeset all translations ====================
        val canvas = Canvas(out)
        val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        val textPaint = TextPaint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG).apply {
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            alpha = 255
        }
        val strokePaint = TextPaint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG).apply {
            style = Paint.Style.STROKE
            strokeJoin = Paint.Join.ROUND
            strokeCap = Paint.Cap.ROUND
            typeface = textPaint.typeface
            alpha = 255
        }

        for (item in prepared) {
            val block = item.block
            val translated = item.translated
            val origRect = item.origRect
            var placementRect = item.placementRect
            val bgColor = item.bgColor

            if (!item.erasedWithFlood) {
                val maskRect = RectF(
                    (origRect.left - 5f).coerceAtLeast(0f),
                    (origRect.top - 4f).coerceAtLeast(0f),
                    (origRect.right + 5f).coerceAtMost(w.toFloat()),
                    (origRect.bottom + 4f).coerceAtMost(h.toFloat())
                )
                fillPaint.color = bgColor
                val corner = if (block.isEnclosedBubble) min(maskRect.width(), maskRect.height()) * 0.28f else 6f
                canvas.drawRoundRect(maskRect, corner, corner, fillPaint)
            }

            // Guard against ultra-skinny vertical side strips wrapping 1 letter per line
            if (!block.isEnclosedBubble && placementRect.height() > placementRect.width() * 2.2f && placementRect.width() < (w * 0.16f)) {
                val minW = (w * 0.20f).roundToInt().coerceAtLeast(placementRect.width())
                val cx = placementRect.centerX()
                val newLeft = (cx - minW / 2).coerceIn(4, max(4, w - minW - 4))
                placementRect = Rect(newLeft, placementRect.top, min(w - 4, newLeft + minW), placementRect.bottom)
                fillPaint.color = Color.argb(242, Color.red(bgColor), Color.green(bgColor), Color.blue(bgColor))
                canvas.drawRoundRect(RectF(placementRect), 8f, 8f, fillPaint)
            }

            val isSfxOrMonster = block.speakerRole == SpeakerRole.MONSTER ||
                ComicSfxEngine.classifySfx(translated) != null
            textPaint.typeface = if (isSfxOrMonster) {
                Typeface.create("sans-serif-black", Typeface.BOLD)
            } else {
                Typeface.create("sans-serif-medium", Typeface.BOLD)
            }
            val inkColor = if (luminance(bgColor) >= 128) Color.rgb(18, 18, 22) else Color.WHITE
            textPaint.color = inkColor

            val insetX = max(3, (placementRect.width() * 0.05f).roundToInt())
            val insetY = max(2, (placementRect.height() * 0.05f).roundToInt())
            val innerW = (placementRect.width() - insetX * 2).coerceAtLeast(22)
            val innerH = (placementRect.height() - insetY * 2).coerceAtLeast(16)

            val maxFont = (origRect.height().toFloat() * 0.50f).coerceIn(20f, 60f)
            val minFont = (w * 0.015f).coerceIn(11f, 18f)
            val fitted = fitStaticLayout(translated, innerW, innerH, textPaint, maxFont, minFont)

            val drawBox = if (fitted.layout.height > innerH) {
                val neededW = max(placementRect.width(), (innerW * 1.22f).roundToInt().coerceAtMost((w * 0.68f).roundToInt()))
                val reFitted = if (neededW > placementRect.width()) {
                    fitStaticLayout(translated, neededW - insetX * 2, fitted.layout.height + 24, textPaint, maxFont, minFont)
                } else fitted
                val neededH = reFitted.layout.height + insetY * 2 + 8
                val cx = placementRect.centerX()
                val cy = placementRect.centerY()
                val expLeft = (cx - neededW / 2).coerceIn(2, max(2, w - neededW - 2))
                val expTop = (cy - neededH / 2).coerceIn(2, max(2, h - neededH - 2))
                val expRect = RectF(
                    expLeft.toFloat(),
                    expTop.toFloat(),
                    min(w - 2, expLeft + neededW).toFloat(),
                    min(h - 2, expTop + neededH).toFloat()
                )
                fillPaint.color = if (block.isEnclosedBubble) bgColor else Color.argb(242, Color.red(bgColor), Color.green(bgColor), Color.blue(bgColor))
                val rx = if (block.isEnclosedBubble) min(expRect.width(), expRect.height()) * 0.24f else 8f
                canvas.drawRoundRect(expRect, rx, rx, fillPaint)
                Triple(reFitted, expRect.centerX(), expRect.centerY())
            } else {
                Triple(fitted, placementRect.exactCenterX(), placementRect.exactCenterY())
            }

            val (finalFit, centerX, centerY) = drawBox
            textPaint.textSize = finalFit.fontSize
            textPaint.color = inkColor
            val drawLeft = centerX - finalFit.layout.width / 2f
            val drawTop = centerY - finalFit.layout.height / 2f

            canvas.save()
            canvas.translate(drawLeft, drawTop)
            if (!item.erasedWithFlood || !block.isEnclosedBubble) {
                strokePaint.typeface = textPaint.typeface
                strokePaint.textSize = finalFit.fontSize
                strokePaint.strokeWidth = (finalFit.fontSize * 0.17f).coerceIn(2.2f, 5.0f)
                strokePaint.color = if (luminance(inkColor) < 128) Color.WHITE else Color.rgb(18, 18, 22)
                StaticLayout.Builder.obtain(translated, 0, translated.length, strokePaint, finalFit.layout.width)
                    .setAlignment(Layout.Alignment.ALIGN_CENTER)
                    .setLineSpacing(0f, 0.96f)
                    .setIncludePad(false)
                    .setHyphenationFrequency(Layout.HYPHENATION_FREQUENCY_NONE)
                    .build()
                    .draw(canvas)
            }
            finalFit.layout.draw(canvas)
            canvas.restore()
        }

        android.util.Log.i("AIComicOcrDiag", "InPageTranslationRenderer drew ${prepared.size} translated bubbles onto ${w}x${h}")
        return out
    }

    /**
     * Erases foreign lettering pixels inside [origRect] and surrounding speech balloon area to [bgColor]
     * while preserving dark outer balloon borders and illustration contours (Panelglass TextEraser logic).
     */
    private fun eraseGlyphsInsidePaper(
        outPixels: IntArray,
        imgW: Int,
        crop: Rect,
        origRect: Rect,
        bgColor: Int
    ): Boolean {
        val cw = crop.width()
        val ch = crop.height()
        if (cw <= 4 || ch <= 4) return false

        val bgLum = luminance(bgColor)
        val isPaperMask = BooleanArray(cw * ch)
        for (y in 0 until ch) {
            val rowOff = (crop.top + y) * imgW
            for (x in 0 until cw) {
                val c = outPixels[rowOff + crop.left + x]
                val dist = abs(luminance(c) - bgLum)
                isPaperMask[y * cw + x] = dist <= 46
            }
        }

        val reached = BooleanArray(cw * ch)
        val queue = IntArray(cw * ch)
        var head = 0
        var tail = 0

        fun seedAt(gx: Int, gy: Int) {
            val lx = gx - crop.left
            val ly = gy - crop.top
            if (lx !in 0 until cw || ly !in 0 until ch) return
            val idx = ly * cw + lx
            if (!reached[idx] && isPaperMask[idx]) {
                reached[idx] = true
                queue[tail++] = idx
            }
        }

        val stepX = max(4, origRect.width() / 6)
        val stepY = max(4, origRect.height() / 6)
        var sy = origRect.top
        while (sy <= origRect.bottom) {
            var sx = origRect.left
            while (sx <= origRect.right) {
                seedAt(sx, sy)
                sx += stepX
            }
            sy += stepY
        }

        if (tail == 0) return false

        val dx = intArrayOf(1, -1, 0, 0)
        val dy = intArrayOf(0, 0, 1, -1)
        while (head < tail) {
            val cur = queue[head++]
            val cx = cur % cw
            val cy = cur / cw
            for (d in 0 until 4) {
                val nx = cx + dx[d]
                val ny = cy + dy[d]
                if (nx in 0 until cw && ny in 0 until ch) {
                    val nIdx = ny * cw + nx
                    if (!reached[nIdx] && isPaperMask[nIdx]) {
                        reached[nIdx] = true
                        queue[tail++] = nIdx
                    }
                }
            }
        }

        if (tail < 24) return false

        val borderOutside = BooleanArray(cw * ch)
        head = 0
        tail = 0
        fun enqueueOutside(lx: Int, ly: Int) {
            if (lx !in 0 until cw || ly !in 0 until ch) return
            val idx = ly * cw + lx
            if (!reached[idx] && !borderOutside[idx]) {
                borderOutside[idx] = true
                queue[tail++] = idx
            }
        }
        for (x in 0 until cw) {
            enqueueOutside(x, 0)
            enqueueOutside(x, ch - 1)
        }
        for (y in 0 until ch) {
            enqueueOutside(0, y)
            enqueueOutside(cw - 1, y)
        }
        while (head < tail) {
            val cur = queue[head++]
            val cx = cur % cw
            val cy = cur / cw
            for (d in 0 until 4) {
                val nx = cx + dx[d]
                val ny = cy + dy[d]
                if (nx in 0 until cw && ny in 0 until ch) {
                    val nIdx = ny * cw + nx
                    if (!reached[nIdx] && !borderOutside[nIdx]) {
                        borderOutside[nIdx] = true
                        queue[tail++] = nIdx
                    }
                }
            }
        }

        val eraseLeft = max(crop.left, origRect.left - 3)
        val eraseTop = max(crop.top, origRect.top - 3)
        val eraseRight = min(crop.right, origRect.right + 3)
        val eraseBottom = min(crop.bottom, origRect.bottom + 3)
        var erasedCount = 0

        for (y in eraseTop until eraseBottom) {
            val ly = y - crop.top
            val rowOff = y * imgW
            for (x in eraseLeft until eraseRight) {
                val lx = x - crop.left
                val idx = ly * cw + lx
                if (!borderOutside[idx]) {
                    outPixels[rowOff + x] = bgColor
                    erasedCount++
                }
            }
        }

        for (ly in 0 until ch) {
            val gy = crop.top + ly
            val rowOff = gy * imgW
            for (lx in 0 until cw) {
                val idx = ly * cw + lx
                if (!reached[idx] && !borderOutside[idx] && gy in (eraseTop - 6)..(eraseBottom + 6)) {
                    outPixels[rowOff + crop.left + lx] = bgColor
                    erasedCount++
                }
            }
        }
        return erasedCount > 0
    }

    private fun findBalloonPaperBox(
        srcPixels: IntArray,
        imgW: Int,
        imgH: Int,
        crop: Rect,
        origRect: Rect,
        bgColor: Int
    ): Rect? {
        val cw = crop.width()
        val ch = crop.height()
        if (cw < 12 || ch < 12) return null

        val bgLum = luminance(bgColor)
        val paper = BooleanArray(cw * ch)
        for (y in 0 until ch) {
            val rowOff = (crop.top + y) * imgW
            for (x in 0 until cw) {
                paper[y * cw + x] = abs(luminance(srcPixels[rowOff + crop.left + x]) - bgLum) <= 46
            }
        }

        for (y in (origRect.top - crop.top).coerceIn(0, ch - 1) until (origRect.bottom - crop.top).coerceIn(0, ch)) {
            for (x in (origRect.left - crop.left).coerceIn(0, cw - 1) until (origRect.right - crop.left).coerceIn(0, cw)) {
                paper[y * cw + x] = true
            }
        }

        val cxSeed = (origRect.centerX() - crop.left).coerceIn(0, cw - 1)
        val cySeed = (origRect.centerY() - crop.top).coerceIn(0, ch - 1)
        val inside = BooleanArray(cw * ch)
        val queue = IntArray(cw * ch)
        var head = 0
        var tail = 0
        val startIdx = cySeed * cw + cxSeed
        inside[startIdx] = true
        queue[tail++] = startIdx

        val dx = intArrayOf(1, -1, 0, 0)
        val dy = intArrayOf(0, 0, 1, -1)
        var count = 0
        var sumX = 0L
        var sumY = 0L
        while (head < tail) {
            val cur = queue[head++]
            val x = cur % cw
            val y = cur / cw
            count++
            sumX += x
            sumY += y
            for (d in 0 until 4) {
                val nx = x + dx[d]
                val ny = y + dy[d]
                if (nx in 0 until cw && ny in 0 until ch) {
                    val nIdx = ny * cw + nx
                    if (!inside[nIdx] && paper[nIdx]) {
                        inside[nIdx] = true
                        queue[tail++] = nIdx
                    }
                }
            }
        }
        if (count < (cw * ch * 0.20f)) return null

        val cx = sumX.toFloat() / count
        val cy = sumY.toFloat() / count
        val maxHw = min(cx, cw - 1 - cx)
        val maxHh = min(cy, ch - 1 - cy)
        var bestRect: Rect? = null
        var bestArea = 0

        for (aspect in listOf<Float?>(null, 0.7f, 1.0f, 1.35f, 1.85f)) {
            var hw = maxHw
            var hh = maxHh
            if (aspect != null && maxHh > 1f) {
                if (maxHw / maxHh > aspect) hw = maxHh * aspect else hh = maxHw / aspect
            }
            var lo = 0f
            var hi = 1f
            repeat(12) {
                val mid = (lo + hi) / 2f
                if (rectFitsInMask(inside, cw, ch, cx, cy, hw * mid, hh * mid)) lo = mid else hi = mid
            }
            if (lo > 0.12f) {
                val rw = (hw * lo * 2f).roundToInt()
                val rh = (hh * lo * 2f).roundToInt()
                val area = rw * rh
                if (area > bestArea) {
                    bestArea = area
                    bestRect = Rect(
                        (crop.left + cx - hw * lo).roundToInt().coerceIn(0, imgW - 1),
                        (crop.top + cy - hh * lo).roundToInt().coerceIn(0, imgH - 1),
                        (crop.left + cx + hw * lo).roundToInt().coerceIn(1, imgW),
                        (crop.top + cy + hh * lo).roundToInt().coerceIn(1, imgH)
                    )
                }
            }
        }
        return bestRect
    }

    private fun rectFitsInMask(mask: BooleanArray, w: Int, h: Int, cx: Float, cy: Float, hw: Float, hh: Float): Boolean {
        val x0 = (cx - hw).roundToInt().coerceIn(0, w - 1)
        val x1 = (cx + hw).roundToInt().coerceIn(0, w - 1)
        val y0 = (cy - hh).roundToInt().coerceIn(0, h - 1)
        val y1 = (cy + hh).roundToInt().coerceIn(0, h - 1)
        val stepX = max(1, (x1 - x0) / 8)
        val stepY = max(1, (y1 - y0) / 8)
        var y = y0
        while (y <= y1) {
            var x = x0
            while (x <= x1) {
                if (!mask[y * w + x]) return false
                x += stepX
            }
            if (!mask[y * w + x1]) return false
            y += stepY
        }
        return true
    }

    private fun fitStaticLayout(
        text: String,
        w: Int,
        h: Int,
        tp: TextPaint,
        maxSize: Float,
        minSize: Float
    ): FittedTextLayout {
        var lo = minSize
        var hi = max(maxSize, minSize + 2f)
        var bestLayout: StaticLayout? = null
        var bestSize = lo

        repeat(10) {
            val mid = (lo + hi) / 2f
            tp.textSize = mid
            val layout = buildLayout(text, w, tp)
            val fitsH = layout.height <= h
            val fitsW = longestUnbreakableRun(text, tp) <= w * 0.96f
            if (fitsH && fitsW) {
                bestLayout = layout
                bestSize = mid
                lo = mid
            } else {
                hi = mid
            }
        }

        if (bestLayout == null) {
            tp.textSize = minSize
            bestSize = minSize
            bestLayout = buildLayout(text, w, tp)
        }
        return FittedTextLayout(bestLayout!!, bestSize)
    }

    private fun buildLayout(text: String, w: Int, tp: TextPaint): StaticLayout =
        StaticLayout.Builder.obtain(text, 0, text.length, tp, w.coerceAtLeast(8))
            .setAlignment(Layout.Alignment.ALIGN_CENTER)
            .setLineSpacing(0f, 0.96f)
            .setIncludePad(false)
            .setHyphenationFrequency(Layout.HYPHENATION_FREQUENCY_NONE)
            .build()

    private fun longestUnbreakableRun(text: String, tp: TextPaint): Float {
        var best = 0f
        var start = -1
        for (i in text.indices) {
            val c = text[i]
            if (c.isWhitespace()) {
                if (start >= 0) {
                    best = max(best, tp.measureText(text, start, i))
                    start = -1
                }
            } else {
                if (start < 0) start = i
                if (c == '-') {
                    best = max(best, tp.measureText(text, start, i + 1))
                    start = -1
                }
            }
        }
        if (start >= 0) best = max(best, tp.measureText(text, start, text.length))
        return best
    }

    private fun luminance(color: Int): Int {
        val r = Color.red(color)
        val g = Color.green(color)
        val b = Color.blue(color)
        return (299 * r + 587 * g + 114 * b) / 1000
    }
}
