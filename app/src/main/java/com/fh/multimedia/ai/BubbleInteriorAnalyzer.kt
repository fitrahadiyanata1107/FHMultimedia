package com.fh.multimedia.ai

import android.graphics.Bitmap
import android.graphics.Color
import com.fh.multimedia.data.model.OcrBlockItem
import com.fh.multimedia.data.model.OcrBox
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Analyzes each OCR text block against the comic page bitmap to:
 * 1. Detect the true speech-bubble interior bounds (via outward ray-casting from text box edges,
 *    inspired by meangrinch/MangaTranslator centroid expansion + jedzqer/manga-translator-android BubbleShapePaths).
 * 2. Sample the bubble interior fill color and contrasting ink color
 *    (inspired by jedzqer/manga-translator-android BubbleColorSampler).
 */
object BubbleInteriorAnalyzer {

    fun analyzeBubbles(bitmap: Bitmap, blocks: List<OcrBlockItem>): List<OcrBlockItem> {
        if (blocks.isEmpty() || bitmap.width <= 0 || bitmap.height <= 0) return blocks

        val w = bitmap.width
        val h = bitmap.height

        // Pixel-proven pre-merge: if two neighboring blocks sit inside the exact same enclosed
        // uniform balloon with zero continuous outline wall dividing them, unify them into 1 bubble.
        val unified = unifyBlocksWithoutSeparatingWall(bitmap, w, h, blocks)

        return unified.map { block ->
            runCatching {
                analyzeSingleBlock(bitmap, w, h, block)
            }.getOrDefault(block)
        }
    }

    private fun unifyBlocksWithoutSeparatingWall(
        bitmap: Bitmap,
        imgW: Int,
        imgH: Int,
        blocks: List<OcrBlockItem>
    ): List<OcrBlockItem> {
        if (blocks.size <= 1) return blocks
        val remaining = blocks.sortedBy { it.box.top }.toMutableList()
        val result = mutableListOf<OcrBlockItem>()
        val maxBridgeGapY = max(imgH * 0.042f, 64f)

        while (remaining.isNotEmpty()) {
            var current = remaining.removeAt(0)
            var mergedAny = true
            while (mergedAny) {
                mergedAny = false
                val bgA = sampleBubbleBackgroundColor(
                    bitmap, imgW, imgH,
                    current.box.left.roundToInt().coerceIn(0, imgW - 1),
                    current.box.top.roundToInt().coerceIn(0, imgH - 1),
                    current.box.right.roundToInt().coerceIn(1, imgW),
                    current.box.bottom.roundToInt().coerceIn(1, imgH)
                )
                if (!isNearUniformColor(bgA)) break

                val iter = remaining.iterator()
                while (iter.hasNext()) {
                    val cand = iter.next()
                    val gapY = max(0f, max(cand.box.top - current.box.bottom, current.box.top - cand.box.bottom))
                    if (gapY > maxBridgeGapY) continue

                    val aW = (current.box.right - current.box.left).coerceAtLeast(16f)
                    val bW = (cand.box.right - cand.box.left).coerceAtLeast(16f)
                    val overlapX = min(current.box.right, cand.box.right) - max(current.box.left, cand.box.left)
                    val centerDistX = abs(((current.box.left + current.box.right) / 2f) - ((cand.box.left + cand.box.right) / 2f))
                    if (overlapX <= min(aW, bW) * 0.10f && centerDistX > imgW * 0.16f) continue

                    val bgB = sampleBubbleBackgroundColor(
                        bitmap, imgW, imgH,
                        cand.box.left.roundToInt().coerceIn(0, imgW - 1),
                        cand.box.top.roundToInt().coerceIn(0, imgH - 1),
                        cand.box.right.roundToInt().coerceIn(1, imgW),
                        cand.box.bottom.roundToInt().coerceIn(1, imgH)
                    )
                    if (!isNearUniformColor(bgB) || colorDistance(bgA, bgB) > 34) continue

                    if (hasClearBalloonInteriorBridge(bitmap, imgW, imgH, current.box, cand.box, bgA)) {
                        val combinedText = if (cand.box.top >= current.box.top - 4f) {
                            "${current.originalText} ${cand.originalText}"
                        } else {
                            "${cand.originalText} ${current.originalText}"
                        }
                        current = current.copy(
                            originalText = combinedText.replace(Regex("\\s+"), " ").trim(),
                            box = OcrBox(
                                left = min(current.box.left, cand.box.left),
                                top = min(current.box.top, cand.box.top),
                                right = max(current.box.right, cand.box.right),
                                bottom = max(current.box.bottom, cand.box.bottom)
                            )
                        )
                        iter.remove()
                        mergedAny = true
                    }
                }
            }
            result += current
        }
        return result
    }

    /**
     * Checks rows between box A and box B: if no continuous dark/foreign balloon border
     * blocks the horizontal corridor between them, they reside inside the exact same speech bubble.
     */
    private fun hasClearBalloonInteriorBridge(
        bitmap: Bitmap,
        imgW: Int,
        imgH: Int,
        a: OcrBox,
        b: OcrBox,
        bgColor: Int
    ): Boolean {
        val topBox = if (a.top <= b.top) a else b
        val botBox = if (a.top <= b.top) b else a

        val yStart = topBox.bottom.roundToInt().coerceIn(0, imgH - 1)
        val yEnd = botBox.top.roundToInt().coerceIn(0, imgH - 1)
        if (yEnd <= yStart) return true

        val corrLeft = max(0, min(topBox.left, botBox.left).roundToInt() + 4)
        val corrRight = min(imgW - 1, max(topBox.right, botBox.right).roundToInt() - 4)
        if (corrRight <= corrLeft) return false

        val xs = buildSampleCoords(corrLeft, corrRight, 13)
        var solidWallRows = 0
        val stepY = max(1, (yEnd - yStart) / 14)
        var y = yStart
        while (y <= yEnd) {
            var bgHits = 0
            for (x in xs) {
                if (colorDistance(bitmap.getPixel(x, y), bgColor) <= 44) {
                    bgHits++
                }
            }
            // If fewer than 3 of 13 columns match interior bg across the gap, a balloon outline/gutter cuts between them
            if (bgHits < 3) {
                solidWallRows++
                if (solidWallRows >= 2) return false
            }
            y += stepY
        }
        return true
    }

    private fun analyzeSingleBlock(
        bitmap: Bitmap,
        imgW: Int,
        imgH: Int,
        block: OcrBlockItem
    ): OcrBlockItem {
        val textLeft = block.box.left.roundToInt().coerceIn(0, imgW - 1)
        val textTop = block.box.top.roundToInt().coerceIn(0, imgH - 1)
        val textRight = block.box.right.roundToInt().coerceIn(textLeft + 1, imgW)
        val textBottom = block.box.bottom.roundToInt().coerceIn(textTop + 1, imgH)

        val textW = (textRight - textLeft).coerceAtLeast(8)
        val textH = (textBottom - textTop).coerceAtLeast(8)

        // 1. Sample interior background color using pixels in & right around the text box
        val bgColor = sampleBubbleBackgroundColor(
            bitmap = bitmap,
            imgW = imgW,
            imgH = imgH,
            left = textLeft,
            top = textTop,
            right = textRight,
            bottom = textBottom
        )
        val textColor = resolveContrastingInkColor(bgColor)

        // 2. Ray-cast outward from middle strips of each edge to locate balloon interior walls
        val maxExpandX = min((textW * 0.65f).roundToInt().coerceAtLeast(22), (imgW * 0.22f).roundToInt())
        val maxExpandY = min((textH * 0.72f).roundToInt().coerceAtLeast(26), (imgH * 0.16f).roundToInt())

        val expandLeft = castHorizontalRay(
            bitmap = bitmap,
            startX = textLeft,
            step = -2,
            maxSteps = maxExpandX / 2,
            yStart = textTop + (textH * 0.25f).roundToInt(),
            yEnd = textBottom - (textH * 0.25f).roundToInt(),
            bgColor = bgColor,
            imgW = imgW,
            imgH = imgH
        )
        val expandRight = castHorizontalRay(
            bitmap = bitmap,
            startX = textRight,
            step = 2,
            maxSteps = maxExpandX / 2,
            yStart = textTop + (textH * 0.25f).roundToInt(),
            yEnd = textBottom - (textH * 0.25f).roundToInt(),
            bgColor = bgColor,
            imgW = imgW,
            imgH = imgH
        )
        val expandUp = castVerticalRay(
            bitmap = bitmap,
            startY = textTop,
            step = -2,
            maxSteps = maxExpandY / 2,
            xStart = textLeft + (textW * 0.25f).roundToInt(),
            xEnd = textRight - (textW * 0.25f).roundToInt(),
            bgColor = bgColor,
            imgW = imgW,
            imgH = imgH
        )
        val expandDown = castVerticalRay(
            bitmap = bitmap,
            startY = textBottom,
            step = 2,
            maxSteps = maxExpandY / 2,
            xStart = textLeft + (textW * 0.25f).roundToInt(),
            xEnd = textRight - (textW * 0.25f).roundToInt(),
            bgColor = bgColor,
            imgW = imgW,
            imgH = imgH
        )

        val boundedCount = listOf(expandLeft.hitWall, expandRight.hitWall, expandUp.hitWall, expandDown.hitWall)
            .count { it }
        val isFlatBubbleBg = isNearUniformColor(bgColor)
        val isEnclosed = (boundedCount >= 2 && isFlatBubbleBg) || boundedCount >= 3

        val bubbleBox = if (isEnclosed) {
            // Keep safe interior padding so text never touches the black balloon border
            val wallLeft = (textLeft - expandLeft.distance).coerceAtLeast(0)
            val wallRight = (textRight + expandRight.distance).coerceAtMost(imgW)
            val wallTop = (textTop - expandUp.distance).coerceAtLeast(0)
            val wallBottom = (textBottom + expandDown.distance).coerceAtMost(imgH)

            val spanW = (wallRight - wallLeft).coerceAtLeast(textW)
            val spanH = (wallBottom - wallTop).coerceAtLeast(textH)
            val insetX = (spanW * 0.045f).coerceIn(2f, 10f)
            val insetY = (spanH * 0.05f).coerceIn(2f, 10f)

            // Guarantee we ALWAYS cover all detected original foreign glyphs cleanly
            val safeLeft = min(textLeft - 4f, wallLeft + insetX).coerceAtLeast(0f)
            val safeRight = max(textRight + 4f, wallRight - insetX).coerceAtMost(imgW.toFloat())
            val safeTop = min(textTop - 3f, wallTop + insetY).coerceAtLeast(0f)
            val safeBottom = max(textBottom + 3f, wallBottom - insetY).coerceAtMost(imgH.toFloat())

            // Safety cap: never grow larger than reasonable speech balloon proportions
            val cappedLeft = max(safeLeft, textLeft - maxExpandX.toFloat())
            val cappedRight = min(safeRight, textRight + maxExpandX.toFloat())
            val cappedTop = max(safeTop, textTop - maxExpandY.toFloat())
            val cappedBottom = min(safeBottom, textBottom + maxExpandY.toFloat())

            OcrBox(
                left = cappedLeft,
                top = cappedTop,
                right = cappedRight.coerceAtLeast(cappedLeft + textW),
                bottom = cappedBottom.coerceAtLeast(cappedTop + textH)
            )
        } else {
            // Unenclosed / SFX / side-margin strip: expand skinny vertical boxes so words don't wrap 1-char per line
            val isSkinnyVertical = textH > textW * 2.2f && textW < (imgW * 0.14f)
            val padX = if (isSkinnyVertical) (imgW * 0.04f).coerceIn(14f, 44f) else (textW * 0.06f).coerceIn(4f, 12f)
            val padY = (textH * 0.06f).coerceIn(3f, 10f)
            val center = (textLeft + textRight) / 2f
            val minReadableW = if (isSkinnyVertical) (imgW * 0.18f).coerceAtLeast(textW.toFloat()) else textW.toFloat()
            val expandedLeft = min(textLeft - padX, center - minReadableW / 2f).coerceAtLeast(0f)
            val expandedRight = max(textRight + padX, expandedLeft + minReadableW).coerceAtMost(imgW.toFloat())
            OcrBox(
                left = expandedLeft,
                top = (textTop - padY).coerceAtLeast(0f),
                right = expandedRight,
                bottom = (textBottom + padY).coerceAtMost(imgH.toFloat())
            )
        }

        return block.copy(
            bubbleBox = bubbleBox,
            isEnclosedBubble = isEnclosed,
            bgColorArgb = bgColor,
            textColorArgb = textColor
        )
    }

    private data class RayResult(val distance: Int, val hitWall: Boolean)

    private fun castHorizontalRay(
        bitmap: Bitmap,
        startX: Int,
        step: Int,
        maxSteps: Int,
        yStart: Int,
        yEnd: Int,
        bgColor: Int,
        imgW: Int,
        imgH: Int
    ): RayResult {
        val sampleYs = buildSampleCoords(yStart.coerceIn(0, imgH - 1), yEnd.coerceIn(0, imgH - 1), 11)
        var lastGoodDist = 0
        var wallStrikes = 0

        for (i in 1..maxSteps) {
            val x = startX + i * step
            if (x < 0 || x >= imgW) {
                return RayResult(lastGoodDist, hitWall = false)
            }
            var matchingCount = 0
            for (y in sampleYs) {
                val px = bitmap.getPixel(x, y)
                if (colorDistance(px, bgColor) <= 44) {
                    matchingCount++
                }
            }
            // Only solid continuous balloon wall (<= 2 of 11 rays still inside bg) ends expansion
            if (matchingCount >= 3) {
                wallStrikes = 0
                lastGoodDist = i * abs(step)
            } else {
                wallStrikes++
                if (wallStrikes >= 3) {
                    return RayResult(lastGoodDist, hitWall = true)
                }
            }
        }
        return RayResult(lastGoodDist, hitWall = false)
    }

    private fun castVerticalRay(
        bitmap: Bitmap,
        startY: Int,
        step: Int,
        maxSteps: Int,
        xStart: Int,
        xEnd: Int,
        bgColor: Int,
        imgW: Int,
        imgH: Int
    ): RayResult {
        val sampleXs = buildSampleCoords(xStart.coerceIn(0, imgW - 1), xEnd.coerceIn(0, imgW - 1), 11)
        var lastGoodDist = 0
        var wallStrikes = 0

        for (i in 1..maxSteps) {
            val y = startY + i * step
            if (y < 0 || y >= imgH) {
                return RayResult(lastGoodDist, hitWall = false)
            }
            var matchingCount = 0
            for (x in sampleXs) {
                val px = bitmap.getPixel(x, y)
                if (colorDistance(px, bgColor) <= 44) {
                    matchingCount++
                }
            }
            // Tolerate broken ink strokes from neighboring lines inside same balloon; only solid wall stops ray
            if (matchingCount >= 3) {
                wallStrikes = 0
                lastGoodDist = i * abs(step)
            } else {
                wallStrikes++
                if (wallStrikes >= 3) {
                    return RayResult(lastGoodDist, hitWall = true)
                }
            }
        }
        return RayResult(lastGoodDist, hitWall = false)
    }

    private fun sampleBubbleBackgroundColor(
        bitmap: Bitmap,
        imgW: Int,
        imgH: Int,
        left: Int,
        top: Int,
        right: Int,
        bottom: Int
    ): Int {
        val margin = 5
        val ringLeft = (left - margin).coerceAtLeast(0)
        val ringTop = (top - margin).coerceAtLeast(0)
        val ringRight = (right + margin).coerceAtMost(imgW - 1)
        val ringBottom = (bottom + margin).coerceAtMost(imgH - 1)

        val samples = mutableListOf<Int>()
        val xSamples = buildSampleCoords(ringLeft, ringRight, 7)
        val ySamples = buildSampleCoords(ringTop, ringBottom, 7)

        // Outer ring pixels around the text box (avoids foreground glyphs)
        for (x in xSamples) {
            samples += bitmap.getPixel(x, ringTop)
            samples += bitmap.getPixel(x, ringBottom)
        }
        for (y in ySamples) {
            samples += bitmap.getPixel(ringLeft, y)
            samples += bitmap.getPixel(ringRight, y)
        }

        if (samples.isEmpty()) return Color.WHITE

        // Prefer the dominant cluster between bright bubble interior and dark bubble interior
        val lightPixels = samples.filter { luminance(it) >= 165 }
        val darkPixels = samples.filter { luminance(it) <= 80 }
        val targetPool = when {
            lightPixels.size * 3 >= samples.size -> lightPixels
            darkPixels.size > lightPixels.size && darkPixels.size * 2 >= samples.size -> darkPixels
            else -> samples
        }

        val sortedR = targetPool.map { Color.red(it) }.sorted()
        val sortedG = targetPool.map { Color.green(it) }.sorted()
        val sortedB = targetPool.map { Color.blue(it) }.sorted()
        val mid = targetPool.size / 2

        val r = sortedR[mid]
        val g = sortedG[mid]
        val b = sortedB[mid]

        // Snap slightly noisy JPEG scan near-white and near-black to crisp typesetting fills
        return when {
            r >= 228 && g >= 228 && b >= 228 -> Color.WHITE
            r <= 34 && g <= 34 && b <= 34 -> Color.rgb(18, 18, 22)
            else -> Color.rgb(r, g, b)
        }
    }

    private fun resolveContrastingInkColor(bgColor: Int): Int {
        return if (luminance(bgColor) >= 128) {
            0xFF141414.toInt()
        } else {
            0xFFFFFFFF.toInt()
        }
    }

    private fun isNearUniformColor(color: Int): Boolean {
        val lum = luminance(color)
        return lum >= 210 || lum <= 50
    }

    private fun luminance(color: Int): Int {
        val r = Color.red(color)
        val g = Color.green(color)
        val b = Color.blue(color)
        return ((299 * r + 587 * g + 114 * b) / 1000)
    }

    private fun colorDistance(c1: Int, c2: Int): Int {
        return abs(Color.red(c1) - Color.red(c2)) +
            abs(Color.green(c1) - Color.green(c2)) +
            abs(Color.blue(c1) - Color.blue(c2))
    }

    private fun buildSampleCoords(start: Int, end: Int, count: Int): List<Int> {
        if (end <= start) return listOf(start)
        val steps = count.coerceAtLeast(2)
        val out = ArrayList<Int>(steps)
        for (i in 0 until steps) {
            val t = i.toFloat() / (steps - 1).toFloat()
            out += (start + (end - start) * t).roundToInt().coerceIn(start, end)
        }
        return out.distinct()
    }
}
