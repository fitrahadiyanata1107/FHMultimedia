package com.fh.multimedia.ai

import com.fh.multimedia.data.model.OcrBox
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/**
 * Pure typesetting helper for in-bubble AI comic translation.
 * Improves readability over raw OCR boxes with:
 * - Punctuation and whitespace cleanup
 * - Balanced line wrapping (avoids single-word orphan lines)
 * - Dynamic font-size estimation fitted to the detected bubble interior
 */
object BubbleTypesetFormatter {

    data class TypesetResult(
        val formattedText: String,
        val fontSizeSp: Float,
        val lineCount: Int
    )

    fun normalizeBubbleText(raw: String): String {
        return raw
            .replace(Regex("\\s+"), " ")
            .replace(Regex("\\s+([,.!?;:])"), "$1")
            .replace(Regex("([,.!?;:])([A-Za-zÀ-ÿ])"), "$1 $2")
            .trim()
    }

    /**
     * Fits translated dialogue into [box] with balanced line breaks and safe padding.
     */
    fun formatForBubble(
        translatedText: String,
        box: OcrBox,
        minFontSp: Float = 10f,
        maxFontSp: Float = 20f
    ): TypesetResult {
        val clean = normalizeBubbleText(translatedText)
        if (clean.isEmpty()) {
            return TypesetResult("", minFontSp, 0)
        }

        val innerW = max(24f, (box.right - box.left) * 0.84f)
        val innerH = max(24f, (box.bottom - box.top) * 0.82f)
        val aspect = (innerW / innerH).coerceIn(0.45f, 3.2f)

        val words = clean.split(" ")
        val estCharsPerLine = max(
            8,
            ceil(sqrt(clean.length * aspect * 1.45)).toInt()
        ).coerceAtMost(max(12, clean.length))

        val wrappedLines = wrapBalanced(words, estCharsPerLine)
        val maxLineChars = wrappedLines.maxOfOrNull { it.length }?.coerceAtLeast(1) ?: 1
        val lineCount = wrappedLines.size.coerceAtLeast(1)

        // Approximate glyph width ~0.58 * fontSize and line height ~1.22 * fontSize
        val sizeByWidth = innerW / (maxLineChars * 0.58f)
        val sizeByHeight = innerH / (lineCount * 1.22f)
        val fitted = min(sizeByWidth, sizeByHeight).coerceIn(minFontSp, maxFontSp)

        return TypesetResult(
            formattedText = wrappedLines.joinToString("\n"),
            fontSizeSp = fitted,
            lineCount = lineCount
        )
    }

    private fun wrapBalanced(words: List<String>, targetCharsPerLine: Int): List<String> {
        if (words.size <= 1) return words
        val lines = mutableListOf<String>()
        val current = StringBuilder()

        for (word in words) {
            if (current.isEmpty()) {
                current.append(word)
            } else if (current.length + 1 + word.length <= targetCharsPerLine) {
                current.append(' ').append(word)
            } else {
                lines.add(current.toString())
                current.setLength(0)
                current.append(word)
            }
        }
        if (current.isNotEmpty()) {
            lines.add(current.toString())
        }

        // Prevent lonely 1-word orphan on the last line when previous line has >= 3 words
        if (lines.size >= 2) {
            val lastWords = lines.last().split(" ")
            val prevWords = lines[lines.lastIndex - 1].split(" ")
            if (lastWords.size == 1 && prevWords.size >= 3) {
                lines[lines.lastIndex - 1] = prevWords.dropLast(1).joinToString(" ")
                lines[lines.lastIndex] = "${prevWords.last()} ${lastWords.first()}"
            }
        }
        return lines
    }
}
