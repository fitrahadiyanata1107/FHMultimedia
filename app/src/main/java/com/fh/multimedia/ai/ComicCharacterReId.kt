package com.fh.multimedia.ai

import android.graphics.Bitmap
import android.graphics.Color
import com.fh.multimedia.data.model.OcrBlockItem
import com.fh.multimedia.data.model.OcrBox
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

data class ReIdCharacterObservation(
    val faceBox: OcrBox,
    val bodyBox: OcrBox,
    val embedding: FloatArray, // 36-dim unified Face/Hair + Body descriptor (comic_char_reid)
    val clusterIndex: Int,
    val isCartoonFaceDetected: Boolean,
    val hairLengthScore: Float, // 0..1 (long side hair framing cheeks/neck -> strong female visual marker)
    val femaleFeatureScore: Float,
    val maleFeatureScore: Float,
    val childFeatureScore: Float,
    val elderFeatureScore: Float,
    val monsterFeatureScore: Float,
    val eyeExpressiveness: Float
)

/**
 * Dual Face+Body Character Re-Identification & Cartoon Portrait Analyzer adapted from:
 * - gsoykan/comic_char_reid (Unified Face + Body embedding alignment for consistent character identity across panels)
 * - luxiangju-PersonAI/iCartoonFace & ksasao/anime-character-detector (cartoon/anime face candidate localization,
 *   bilateral eye/chin geometry, and long vs short hair framing silhouettes)
 * - ragavsachdeva/magi (UnionFind intra-page character clustering & panel-constrained tail matching)
 */
object ComicCharacterReId {

    /**
     * Locates the drawn character head + upper body within [panelBox] along the speech-bubble tail direction,
     * extracts a unified 36-dim visual identity embedding, and computes facial/hair/attire gender cues.
     */
    fun analyzePointedCharacter(
        bitmap: Bitmap,
        panelBox: OcrBox,
        bubbleBox: OcrBox,
        tailDirection: BubbleTailDirection,
        isDarkBubble: Boolean
    ): ReIdCharacterObservation {
        val imgW = bitmap.width.coerceAtLeast(16)
        val imgH = bitmap.height.coerceAtLeast(16)

        val pLeft = panelBox.left.roundToInt().coerceIn(0, imgW - 8)
        val pTop = panelBox.top.roundToInt().coerceIn(0, imgH - 8)
        val pRight = panelBox.right.roundToInt().coerceIn(pLeft + 8, imgW)
        val pBottom = panelBox.bottom.roundToInt().coerceIn(pTop + 8, imgH)
        val pW = (pRight - pLeft).coerceAtLeast(16)
        val pH = (pBottom - pTop).coerceAtLeast(16)

        val bLeft = bubbleBox.left.roundToInt()
        val bTop = bubbleBox.top.roundToInt()
        val bRight = bubbleBox.right.roundToInt()
        val bBottom = bubbleBox.bottom.roundToInt()
        val bW = (bRight - bLeft).coerceAtLeast(12)
        val bH = (bBottom - bTop).coerceAtLeast(12)

        // Constrain search cone inside the enclosing panel (prevents picking characters from another panel)
        val searchW = (bW * 1.65f).roundToInt().coerceIn((pW * 0.25f).roundToInt(), (pW * 0.62f).roundToInt())
        val searchH = (bH * 1.95f).roundToInt().coerceIn((pH * 0.28f).roundToInt(), (pH * 0.68f).roundToInt())

        val (rawLeft, rawTop) = when (tailDirection) {
            BubbleTailDirection.LEFT_DOWN -> (bLeft - searchW * 2 / 3) to (bBottom + 4)
            BubbleTailDirection.RIGHT_DOWN -> (bRight - searchW / 3) to (bBottom + 4)
            BubbleTailDirection.CENTER_DOWN -> ((bLeft + bRight) / 2 - searchW / 2) to (bBottom + 4)
            BubbleTailDirection.LEFT -> (bLeft - searchW - 4) to (bTop - bH / 4)
            BubbleTailDirection.RIGHT -> (bRight + 4) to (bTop - bH / 4)
            BubbleTailDirection.LEFT_UP -> (bLeft - searchW * 2 / 3) to (bTop - searchH - 4)
            BubbleTailDirection.RIGHT_UP -> (bRight - searchW / 3) to (bTop - searchH - 4)
            BubbleTailDirection.NONE -> {
                val cx = (bLeft + bRight) / 2
                val panelMidX = (pLeft + pRight) / 2
                if (cx < panelMidX) (bRight + 6) to max(pTop, bTop) else (bLeft - searchW - 6) to max(pTop, bTop)
            }
        }

        val cLeft = rawLeft.coerceIn(pLeft, max(pLeft, pRight - 16))
        val cTop = rawTop.coerceIn(pTop, max(pTop, pBottom - 16))
        val cRight = (cLeft + searchW).coerceIn(cLeft + 12, pRight)
        val cBottom = (cTop + searchH).coerceIn(cTop + 12, pBottom)

        // 1. Subdivide ROI into Upper Face+Hair Zone (46%) & Lower Body/Attire Zone (54%) per comic_char_reid
        val faceBottom = (cTop + ((cBottom - cTop) * 0.46f).roundToInt()).coerceIn(cTop + 6, cBottom)
        val faceBox = OcrBox(cLeft.toFloat(), cTop.toFloat(), cRight.toFloat(), faceBottom.toFloat())
        val bodyBox = OcrBox(cLeft.toFloat(), faceBottom.toFloat(), cRight.toFloat(), cBottom.toFloat())

        // 2. Analyze Cartoon/Anime Face + Hair Framing + Symmetry (iCartoonFace + anime-character-detector)
        var skinCount = 0
        var pastelHairFace = 0
        var sideHairMassPixels = 0
        var jawCenterLightPixels = 0
        var eyeBandEdgePairs = 0
        var totalFacePx = 0

        val fW = (cRight - cLeft).coerceAtLeast(8)
        val fH = (faceBottom - cTop).coerceAtLeast(8)
        val stepFX = max(2, fW / 18)
        val stepFY = max(2, fH / 16)
        val hsv = FloatArray(3)

        val faceHueHist = FloatArray(12)
        val bodyHueHist = FloatArray(12)
        val grayStats = FloatArray(12) // binned luminance/contrast signature for B&W manga support!

        for (y in cTop until faceBottom step stepFY) {
            val relY = (y - cTop).toFloat() / fH.toFloat()
            for (x in cLeft until cRight step stepFX) {
                val relX = (x - cLeft).toFloat() / fW.toFloat()
                val px = bitmap.getPixel(x, y)
                val r = Color.red(px)
                val g = Color.green(px)
                val b = Color.blue(px)
                val lum = (299 * r + 587 * g + 114 * b) / 1000
                if (lum > 246 && abs(r - g) < 10 && abs(g - b) < 10) continue
                totalFacePx++

                Color.colorToHSV(px, hsv)
                val hueIdx = ((hsv[0] / 30f).toInt()).coerceIn(0, 11)
                faceHueHist[hueIdx] += 1f
                grayStats[(lum / 22).coerceIn(0, 11)] += 1f

                val isSkin = (hsv[0] in 8f..45f) && hsv[1] in 0.09f..0.52f && hsv[2] >= 0.56f && r > b
                if (isSkin) {
                    skinCount++
                    if (relY > 0.55f && relX in 0.28f..0.72f) jawCenterLightPixels++
                }
                if (relY > 0.55f && (relX < 0.26f || relX > 0.74f) && !isSkin && lum < 210) {
                    // Long side-hair framing the jawline/neck (classic anime/manhwa female silhouette)
                    sideHairMassPixels++
                }
                if ((hsv[0] >= 285f || hsv[0] <= 18f || hsv[0] in 36f..58f) && hsv[1] in 0.16f..0.78f && hsv[2] >= 0.48f) {
                    pastelHairFace++
                }
                if (relY in 0.28f..0.58f && relX in 0.22f..0.78f && lum < 95 && x + stepFX < cRight) {
                    val rightPx = bitmap.getPixel(x + stepFX, y)
                    val rightLum = (299 * Color.red(rightPx) + 587 * Color.green(rightPx) + 114 * Color.blue(rightPx)) / 1000
                    if (abs(lum - rightLum) > 55) eyeBandEdgePairs++
                }
            }
        }

        // 3. Analyze Body / Attire Zone (lower 54%)
        var bodyTotal = 0
        var bodyPastelFemale = 0
        var bodyDarkSuitMale = 0
        var bodyVibrantChild = 0
        var bodySilverElder = 0
        var bodyDemonCrimson = 0
        var bodySoftTransitions = 0
        var bodyHardEdges = 0
        var prevBodyLum = -1

        val bStepX = max(2, fW / 18)
        val bStepY = max(2, (cBottom - faceBottom).coerceAtLeast(8) / 16)
        for (y in faceBottom until cBottom step bStepY) {
            for (x in cLeft until cRight step bStepX) {
                val px = bitmap.getPixel(x, y)
                val r = Color.red(px)
                val g = Color.green(px)
                val b = Color.blue(px)
                val lum = (299 * r + 587 * g + 114 * b) / 1000
                if (lum > 246 && abs(r - g) < 10 && abs(g - b) < 10) continue
                bodyTotal++

                Color.colorToHSV(px, hsv)
                val hue = hsv[0]
                val sat = hsv[1]
                val valB = hsv[2]
                bodyHueHist[((hue / 30f).toInt()).coerceIn(0, 11)] += 1f

                if ((hue >= 280f || hue <= 16f) && sat in 0.14f..0.78f && valB >= 0.45f) bodyPastelFemale++
                if (valB < 0.36f && (hue in 190f..255f || sat < 0.22f)) bodyDarkSuitMale++
                if (sat >= 0.62f && valB >= 0.72f) bodyVibrantChild++
                if (sat in 0.02f..0.14f && lum in 150..215) bodySilverElder++
                if ((hue >= 330f || hue <= 12f) && sat >= 0.55f && valB in 0.14f..0.48f) bodyDemonCrimson++

                if (prevBodyLum >= 0) {
                    val d = abs(lum - prevBodyLum)
                    if (d in 4..26) bodySoftTransitions++ else if (d >= 64) bodyHardEdges++
                }
                prevBodyLum = lum
            }
        }

        // 4. Construct L2-normalized 36-dim Unified Face+Body Embedding (12 face hue + 12 body hue + 12 gray/luma)
        val emb = FloatArray(36)
        for (i in 0 until 12) {
            emb[i] = faceHueHist[i]
            emb[12 + i] = bodyHueHist[i]
            emb[24 + i] = grayStats[i]
        }
        var sumSq = 0f
        for (v in emb) sumSq += v * v
        val invNorm = if (sumSq > 1e-6f) 1f / sqrt(sumSq) else 0f
        if (invNorm > 0f) {
            for (i in emb.indices) emb[i] *= invNorm
        }

        val safeFaceTotal = totalFacePx.coerceAtLeast(1).toFloat()
        val safeBodyTotal = bodyTotal.coerceAtLeast(1).toFloat()
        val cartoonFaceDetected = (skinCount / safeFaceTotal) >= 0.08f && eyeBandEdgePairs >= 2
        val hairLengthScore = ((sideHairMassPixels / safeFaceTotal) * 3.2f).coerceIn(0f, 1f)
        val eyeExpressiveness = (eyeBandEdgePairs / 12f).coerceIn(0f, 1f)

        var femScore = 0f
        femScore += ((pastelHairFace / safeFaceTotal) * 2.1f).coerceIn(0f, 0.45f)
        femScore += ((bodyPastelFemale / safeBodyTotal) * 2.1f).coerceIn(0f, 0.45f)
        if (hairLengthScore >= 0.34f && jawCenterLightPixels >= 2) femScore += 0.24f
        if (bodySoftTransitions > bodyHardEdges * 1.15f && cartoonFaceDetected) femScore += 0.15f

        var maleScore = 0f
        maleScore += ((bodyDarkSuitMale / safeBodyTotal) * 2.1f).coerceIn(0f, 0.55f)
        if (hairLengthScore < 0.22f && cartoonFaceDetected) maleScore += 0.20f
        if (bodyHardEdges > bodySoftTransitions && (pastelHairFace / safeFaceTotal) < 0.10f) maleScore += 0.16f

        val childScore = ((bodyVibrantChild / safeBodyTotal) * 1.8f).coerceIn(0f, 0.65f)
        val elderScore = ((bodySilverElder / safeBodyTotal) * 1.7f).coerceIn(0f, 0.55f)
        var monsterScore = ((bodyDemonCrimson / safeBodyTotal) * 2.2f).coerceIn(0f, 0.70f)
        if (isDarkBubble) monsterScore = (monsterScore + 0.35f).coerceAtMost(1f)

        return ReIdCharacterObservation(
            faceBox = faceBox,
            bodyBox = bodyBox,
            embedding = emb,
            clusterIndex = -1,
            isCartoonFaceDetected = cartoonFaceDetected,
            hairLengthScore = hairLengthScore,
            femaleFeatureScore = femScore.coerceIn(0f, 1f),
            maleFeatureScore = maleScore.coerceIn(0f, 1f),
            childFeatureScore = childScore,
            elderFeatureScore = elderScore,
            monsterFeatureScore = monsterScore,
            eyeExpressiveness = eyeExpressiveness
        )
    }

    /**
     * Clusters character observations on a page using Magi's Union-Find connected components
     * over dual Face+Body cosine similarity, ensuring repeated appearances in multiple panels
     * share a single speaker cluster ID!
     */
    fun clusterCharactersUnionFind(
        observations: List<ReIdCharacterObservation>,
        similarityThreshold: Float = 0.84f
    ): List<Int> {
        val n = observations.size
        if (n == 0) return emptyList()
        if (n == 1) return listOf(0)

        val parent = IntArray(n) { it }
        fun find(x: Int): Int {
            var cur = x
            while (parent[cur] != cur) {
                parent[cur] = parent[parent[cur]]
                cur = parent[cur]
            }
            return cur
        }
        fun unite(a: Int, b: Int) {
            val ra = find(a)
            val rb = find(b)
            if (ra != rb) parent[rb] = ra
        }

        for (i in 0 until n) {
            for (j in i + 1 until n) {
                val sim = CharacterMemoryHub.cosineSimilarity(observations[i].embedding, observations[j].embedding)
                if (sim >= similarityThreshold) {
                    unite(i, j)
                }
            }
        }

        val rootToCluster = mutableMapOf<Int, Int>()
        return List(n) { i ->
            val r = find(i)
            rootToCluster.getOrPut(r) { rootToCluster.size }
        }
    }
}
