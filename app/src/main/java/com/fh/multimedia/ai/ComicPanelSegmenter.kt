package com.fh.multimedia.ai

import android.graphics.Bitmap
import android.graphics.Color
import com.fh.multimedia.data.model.OcrBlockItem
import com.fh.multimedia.data.model.OcrBox
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

data class DetectedPanel(
    val index: Int,
    val box: OcrBox
)

/**
 * Comic Panel Detection & DAG Reading-Order Engine adapted from:
 * - ragavsachdeva/magi (recursive panel bounding + get_text_to_panel_mapping + within-panel reading order)
 * - johnsonman/Comic-content-detection-and-segmentation (multi-gutter horizontal & vertical panel cuts)
 */
object ComicPanelSegmenter {

    fun detectPanels(bitmap: Bitmap): List<DetectedPanel> {
        val w = bitmap.width
        val h = bitmap.height
        if (w < 60 || h < 60) {
            return listOf(DetectedPanel(0, OcrBox(0f, 0f, w.toFloat(), h.toFloat())))
        }

        // Step 1: Detect horizontal gutter bands (uniform bright or dark horizontal gaps across page)
        val rowBands = detectHorizontalPanelBands(bitmap, w, h)
        val rawRects = mutableListOf<OcrBox>()

        // Step 2: Only split compact side-by-side comic rows vertically (never split tall vertical strip scenes horizontally!)
        for ((yTop, yBot) in rowBands) {
            val bandH = yBot - yTop
            val cols = if (bandH <= w * 1.15f) {
                splitBandVertically(bitmap, w, yTop, yBot)
            } else {
                listOf(0 to w)
            }
            for ((xLeft, xRight) in cols) {
                if ((xRight - xLeft) >= w * 0.14f && (yBot - yTop) >= h * 0.05f) {
                    rawRects += OcrBox(xLeft.toFloat(), yTop.toFloat(), xRight.toFloat(), yBot.toFloat())
                }
            }
        }

        if (rawRects.isEmpty()) {
            return listOf(DetectedPanel(0, OcrBox(0f, 0f, w.toFloat(), h.toFloat())))
        }
        return rawRects.mapIndexed { idx, box -> DetectedPanel(idx, box) }
    }

    /**
     * Maps each bubble to its best enclosing panel (max overlap area, fallback minimum box distance)
     * and orders bubbles strictly panel-by-panel using Magi's corner-reference sorting inside each panel.
     */
    fun assignAndOrderBubblesByPanels(
        bitmap: Bitmap,
        blocks: List<OcrBlockItem>,
        rightToLeft: Boolean
    ): Pair<List<DetectedPanel>, List<Pair<OcrBlockItem, Int>>> {
        if (blocks.isEmpty()) return emptyList<DetectedPanel>() to emptyList()
        val panels = orderPanels(detectPanels(bitmap), rightToLeft)

        val mapped = blocks.map { block ->
            val bBox = block.bubbleBox
            var bestPanelIdx = 0
            var bestOverlap = 0f
            var minDist = Float.MAX_VALUE

            panels.forEachIndexed { orderIdx, panel ->
                val interArea = intersectionArea(bBox, panel.box)
                if (interArea > bestOverlap) {
                    bestOverlap = interArea
                    bestPanelIdx = orderIdx
                }
                val dist = boxDistance(bBox, panel.box)
                if (bestOverlap <= 0f && dist < minDist) {
                    minDist = dist
                    bestPanelIdx = orderIdx
                }
            }
            block to bestPanelIdx
        }

        // Sort strictly by Panel reading index first, then Magi's corner-reference order within each panel
        val grouped = mapped.groupBy { it.second }
        val ordered = mutableListOf<Pair<OcrBlockItem, Int>>()
        for (pIdx in grouped.keys.sorted()) {
            val panel = panels.getOrNull(pIdx)
            val panelItems = grouped[pIdx].orEmpty()
            val sortedInside = if (panel != null && panelItems.size > 1) {
                sortWithinPanel(panelItems, panel.box, rightToLeft)
            } else {
                panelItems.sortedBy { it.first.box.top }
            }
            ordered += sortedInside
        }
        return panels to ordered
    }

    private fun orderPanels(panels: List<DetectedPanel>, rightToLeft: Boolean): List<DetectedPanel> {
        if (panels.size <= 1) return panels
        // Group two panels into one row ONLY if they genuinely stand side-by-side vertically (>= 45% Y-overlap)
        val sortedByTop = panels.sortedBy { it.box.top }
        val bands = mutableListOf<MutableList<DetectedPanel>>()

        for (p in sortedByTop) {
            val lastBand = bands.lastOrNull()
            if (lastBand == null) {
                bands += mutableListOf(p)
            } else {
                val anchor = lastBand.first()
                val anchorH = (anchor.box.bottom - anchor.box.top).coerceAtLeast(1f)
                val pH = (p.box.bottom - p.box.top).coerceAtLeast(1f)
                val overlapY = min(p.box.bottom, anchor.box.bottom) - max(p.box.top, anchor.box.top)
                if (overlapY >= min(anchorH, pH) * 0.45f) {
                    lastBand += p
                } else {
                    bands += mutableListOf(p)
                }
            }
        }

        var seq = 0
        return bands.flatMap { band ->
            val orderedBand = if (rightToLeft) {
                band.sortedWith(compareByDescending<DetectedPanel> { it.box.right }.thenBy { it.box.top })
            } else {
                band.sortedWith(compareBy<DetectedPanel> { it.box.left }.thenBy { it.box.top })
            }
            orderedBand.map { it.copy(index = seq++) }
        }
    }

    private fun sortWithinPanel(
        items: List<Pair<OcrBlockItem, Int>>,
        panelBox: OcrBox,
        rightToLeft: Boolean
    ): List<Pair<OcrBlockItem, Int>> {
        if (items.size <= 1) return items
        // Strict Top-to-Bottom horizontal tier sorting (never Euclidean hypot, which flips upper-right vs lower-left!)
        val sortedByTop = items.sortedBy { it.first.bubbleBox.top }
        val tiers = mutableListOf<MutableList<Pair<OcrBlockItem, Int>>>()

        for (entry in sortedByTop) {
            val b = entry.first.bubbleBox
            val lastTier = tiers.lastOrNull()
            if (lastTier == null) {
                tiers += mutableListOf(entry)
            } else {
                val anchor = lastTier.first().first.bubbleBox
                val aH = (anchor.bottom - anchor.top).coerceAtLeast(12f)
                val bH = (b.bottom - b.top).coerceAtLeast(12f)
                val overlapY = min(b.bottom, anchor.bottom) - max(b.top, anchor.top)
                val sideBySide = overlapY >= min(aH, bH) * 0.45f && abs(b.top - anchor.top) <= min(aH, bH) * 0.42f
                if (sideBySide) {
                    lastTier += entry
                } else {
                    tiers += mutableListOf(entry)
                }
            }
        }

        return tiers.flatMap { tier ->
            if (rightToLeft) {
                tier.sortedWith(compareByDescending<Pair<OcrBlockItem, Int>> { it.first.bubbleBox.right }.thenBy { it.first.bubbleBox.top })
            } else {
                tier.sortedWith(compareBy<Pair<OcrBlockItem, Int>> { it.first.bubbleBox.left }.thenBy { it.first.bubbleBox.top })
            }
        }
    }

    private fun detectHorizontalPanelBands(bitmap: Bitmap, w: Int, h: Int): List<Pair<Int, Int>> {
        val stepX = max(4, w / 28)
        val stepY = max(2, h / 260)
        val minBandH = max(36, (h * 0.045f).roundToInt())

        val isGutterRow = BooleanArray(h)
        for (y in 0 until h step stepY) {
            val gutter = isUniformRowGutter(bitmap, y, w, stepX)
            for (dy in 0 until stepY) {
                if (y + dy < h) isGutterRow[y + dy] = gutter
            }
        }

        val bands = mutableListOf<Pair<Int, Int>>()
        var inContent = false
        var startY = 0
        for (y in 0 until h) {
            if (!isGutterRow[y] && !inContent) {
                inContent = true
                startY = y
            } else if (isGutterRow[y] && inContent) {
                inContent = false
                if (y - startY >= minBandH) {
                    bands += startY to y
                }
            }
        }
        if (inContent && h - startY >= minBandH) {
            bands += startY to h
        }

        // Merge tiny gaps (< 10px) inside the same artwork panel
        if (bands.size <= 1) return bands.ifEmpty { listOf(0 to h) }
        val merged = mutableListOf(bands.first())
        val minGutterGap = max(8, (h * 0.008f).roundToInt())
        for (i in 1 until bands.size) {
            val prev = merged.last()
            val cur = bands[i]
            if (cur.first - prev.second < minGutterGap) {
                merged[merged.lastIndex] = prev.first to cur.second
            } else {
                merged += cur
            }
        }
        return merged
    }

    private fun splitBandVertically(bitmap: Bitmap, w: Int, yTop: Int, yBot: Int): List<Pair<Int, Int>> {
        val bandH = yBot - yTop
        if (bandH < 40) return listOf(0 to w)
        val stepX = max(2, w / 160)
        val stepY = max(4, bandH / 22)
        val minColW = max(50, (w * 0.16f).roundToInt())

        val isGutterCol = BooleanArray(w)
        for (x in 0 until w step stepX) {
            val gutter = isUniformColGutter(bitmap, x, yTop, yBot, stepY)
            for (dx in 0 until stepX) {
                if (x + dx < w) isGutterCol[x + dx] = gutter
            }
        }

        val cols = mutableListOf<Pair<Int, Int>>()
        var inContent = false
        var startX = 0
        for (x in 0 until w) {
            if (!isGutterCol[x] && !inContent) {
                inContent = true
                startX = x
            } else if (isGutterCol[x] && inContent) {
                inContent = false
                if (x - startX >= minColW) {
                    cols += startX to x
                }
            }
        }
        if (inContent && w - startX >= minColW) {
            cols += startX to w
        }
        return cols.ifEmpty { listOf(0 to w) }
    }

    private fun isUniformRowGutter(bitmap: Bitmap, y: Int, w: Int, stepX: Int): Boolean {
        var uniformWhite = 0
        var uniformBlack = 0
        var total = 0
        for (x in (w * 0.05f).roundToInt() until (w * 0.95f).roundToInt() step stepX) {
            val px = bitmap.getPixel(x, y)
            val r = Color.red(px)
            val g = Color.green(px)
            val b = Color.blue(px)
            val lum = (299 * r + 587 * g + 114 * b) / 1000
            total++
            if (lum >= 240 && abs(r - g) < 12 && abs(g - b) < 12) uniformWhite++
            else if (lum <= 18 && abs(r - g) < 12 && abs(g - b) < 12) uniformBlack++
        }
        if (total == 0) return false
        return uniformWhite >= total * 0.90f || uniformBlack >= total * 0.92f
    }

    private fun isUniformColGutter(bitmap: Bitmap, x: Int, yTop: Int, yBot: Int, stepY: Int): Boolean {
        var uniformWhite = 0
        var uniformBlack = 0
        var total = 0
        for (y in yTop until yBot step stepY) {
            val px = bitmap.getPixel(x, y)
            val r = Color.red(px)
            val g = Color.green(px)
            val b = Color.blue(px)
            val lum = (299 * r + 587 * g + 114 * b) / 1000
            total++
            if (lum >= 242 && abs(r - g) < 12 && abs(g - b) < 12) uniformWhite++
            else if (lum <= 16 && abs(r - g) < 12 && abs(g - b) < 12) uniformBlack++
        }
        if (total == 0) return false
        return uniformWhite >= total * 0.92f || uniformBlack >= total * 0.93f
    }

    private fun intersectionArea(a: OcrBox, b: OcrBox): Float {
        val iw = (min(a.right, b.right) - max(a.left, b.left)).coerceAtLeast(0f)
        val ih = (min(a.bottom, b.bottom) - max(a.top, b.top)).coerceAtLeast(0f)
        return iw * ih
    }

    private fun boxDistance(a: OcrBox, b: OcrBox): Float {
        val dx = max(0f, max(b.left - a.right, a.left - b.right))
        val dy = max(0f, max(b.top - a.bottom, a.top - b.bottom))
        return hypot(dx, dy)
    }
}
