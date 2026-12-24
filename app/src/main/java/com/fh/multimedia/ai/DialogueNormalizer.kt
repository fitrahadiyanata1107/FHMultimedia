package com.fh.multimedia.ai

import com.fh.multimedia.data.model.OcrBlockItem
import com.fh.multimedia.data.model.OcrBox
import com.fh.multimedia.data.model.SpeakerRole
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

private enum class HorizontalZone {
    LEFT, CENTER, RIGHT
}

/**
 * Cleans comic OCR output, merges fragmented lines into full speech bubbles,
 * normalizes Indonesian/English ALL-CAPS text so TTS never spells letters out,
 * and infers 7 distinct character speaker profiles using exact-word context
 * plus balloon spatial geometry and scene turn alternation.
 */
object DialogueNormalizer {

    private val watermarkNoise = listOf(
        "komiku.org", "komiku.id", "komiku.co", "mangadex", "baca komik",
        "bacamanga", "kiryuu", "westmanga", "komikcast", "shinigami",
        "www.", "http://", "https://", ".com", ".org", ".net"
    )

    private val indoShorthand = mapOf(
        "yg" to "yang",
        "dgn" to "dengan",
        "tdk" to "tidak",
        "gk" to "nggak",
        "gak" to "nggak",
        "ga" to "nggak",
        "ngga" to "nggak",
        "nda" to "nggak",
        "ndak" to "nggak",
        "kagak" to "nggak",
        "bgt" to "banget",
        "bngt" to "banget",
        "org" to "orang",
        "udh" to "udah",
        "ud" to "udah",
        "sdh" to "sudah",
        "blm" to "belum",
        "blom" to "belum",
        "knp" to "kenapa",
        "napa" to "kenapa",
        "gmn" to "gimana",
        "gmna" to "gimana",
        "krn" to "karena",
        "karna" to "karena",
        "jgn" to "jangan",
        "km" to "kamu",
        "kmu" to "kamu",
        "lu" to "kamu",
        "lo" to "kamu",
        "elu" to "kamu",
        "sy" to "saya",
        "gw" to "aku",
        "gue" to "aku",
        "ane" to "aku",
        "ente" to "kamu",
        "aku" to "aku",
        "sm" to "sama",
        "tp" to "tapi",
        "tpi" to "tapi",
        "klo" to "kalau",
        "kl" to "kalau",
        "klu" to "kalau",
        "kalo" to "kalau",
        "dlm" to "dalam",
        "utk" to "untuk",
        "untk" to "untuk",
        "lg" to "lagi",
        "lgi" to "lagi",
        "bkn" to "bukan",
        "trs" to "terus",
        "trus" to "terus",
        "skrg" to "sekarang",
        "skg" to "sekarang",
        "emg" to "memang",
        "emang" to "memang",
        "bs" to "bisa",
        "bsa" to "bisa",
        "dpt" to "dapat",
        "jg" to "juga",
        "jga" to "juga",
        "aj" to "saja",
        "aja" to "aja",
        "sbg" to "sebagai",
        "spt" to "seperti",
        "sprt" to "seperti",
        "spy" to "supaya",
        "dr" to "dari",
        "drpd" to "daripada",
        "pd" to "pada",
        "kpd" to "kepada",
        "cpt" to "cepat",
        "cepet" to "cepat",
        "bbrp" to "beberapa",
        "jd" to "jadi",
        "jdi" to "jadi",
        "mjd" to "menjadi",
        "dtg" to "datang",
        "plg" to "pulang",
        "prnh" to "pernah",
        "ntar" to "sebentar",
        "bntr" to "sebentar",
        "bentar" to "sebentar",
        "bsk" to "besok",
        "kmrn" to "kemarin",
        "mlm" to "malam",
        "pg" to "pagi",
        "pls" to "tolong",
        "plis" to "tolong",
        "thx" to "terima kasih",
        "tq" to "terima kasih",
        "makasih" to "terima kasih",
        "mksih" to "terima kasih",
        "sry" to "maaf",
        "sori" to "maaf",
        "omg" to "ya tuhan",
        "btw" to "omong-omong",
        "wkwk" to "haha",
        "wkwkwk" to "hahaha",
        "wkwkwkwk" to "hahaha",
        // Comic & RPG abbreviations that TTS must never spell letter-by-letter
        "lv" to "level",
        "lvl" to "level",
        "hp" to "darah",
        "mp" to "mana",
        "exp" to "pengalaman",
        "atk" to "serangan",
        "def" to "pertahanan",
        "str" to "kekuatan",
        "agi" to "kelincahan",
        "ch" to "chapter",
        "chap" to "chapter",
        "ep" to "episode",
        "eps" to "episode",
        "vol" to "volume",
        "mr" to "tuan",
        "mrs" to "nyonya",
        "ms" to "nona",
        "dr" to "dokter",
        "prof" to "profesor",
        "st" to "jalan",
        "vs" to "lawan",
        "ok" to "oke",
        "oky" to "oke"
    )

    private val preservedHyphenPrefixes = setOf(
        "non", "anti", "sub", "pro", "pasca", "pra", "antar", "tuna", "serba",
        "ex", "co", "pre", "re", "un", "self", "semi", "multi", "ultra", "mega", "mini"
    )

    private val preservedAsymmetricPairs = setOf(
        "terus-menerus", "sayur-mayur", "bolak-balik", "warna-warni", "ramah-tamah",
        "serba-serbi", "porak-poranda", "hiruk-pikuk", "mondar-mandir", "simpang-siur",
        "gerak-gerik", "seluk-beluk", "teka-teki", "kacau-balau", "gopoh-gapah",
        "berlari-lari", "berjalan-jalan", "tertawa-tawa", "menangis-nangis", "terburu-buru",
        "bersama-sama", "masing-masing", "sehari-hari", "lama-lama", "sedikit-dikit"
    )

    private val validShortWords = setOf(
        "ya", "di", "ke", "ku", "mu", "ia", "oh", "ah", "eh", "hm",
        "ha", "hi", "ho", "no", "ok", "oi", "yo", "wa", "si", "uh",
        "go", "do", "to", "in", "on", "at", "is", "it", "he", "we", "me", "my"
    )

    private val monsterCues = listOf(
        "graa", "graaa", "groa", "groar", "roar", "grrr", "grr", "krrr",
        "hwaa", "aaargh", "aargh", "rawr", "kraa", "skree",
        "muahaha", "kuahaha", "bwahaha", "kekeke",
        "monster", "iblis", "setan", "raja iblis", "siluman", "naga", "goblin",
        "orc", "troll", "raksasa", "serigala", "mangsa", "santap",
        "kubunuh", "kuhancurkan", "hancurkan", "binasa", "musnah", "mati kau",
        "manusia lemah", "serangga", "makhluk", "darah",
        "demon", "beast", "dragon", "devour", "crush", "insignificant", "mortal", "humans", "weakling"
    )

    private val monsterAggressiveCues = listOf(
        "mati", "bunuh", "hancur", "lemah", "serang", "musnah", "binasa", "die", "kill", "destroy"
    )

    private val elderCues = listOf(
        "kakek", "nenek", "eyang", "aki", "nini", "tetua", "sesepuh",
        "mahaguru", "guru besar", "pak tua", "bu tua", "orang tua",
        "nak", "anakku", "cucu", "cucuku", "anak muda", "muridku",
        "zaman dulu", "masa lalu", "sudah tua", "pendahulu",
        "grandfather", "grandpa", "grandma", "grandmother",
        "elder", "old man", "old woman", "sensei", "young one", "disciple", "back in my day"
    )

    private val boyCues = listOf(
        "jagoan", "bocil", "bocah", "adik", "kun", "nii-chan", "nii-san",
        "keren", "hebat", "seru", "main", "hore", "yeay", "wah", "wih",
        "paman", "om", "big sis", "big bro", "mommy", "daddy", "cool", "awesome"
    )

    private val girlCues = listOf(
        "chan", "onii-chan", "onee-chan", "oppa", "unnie",
        "boneka", "cantik", "lucu", "imut", "manis",
        "kyaa", "kyah", "uwaa", "hihi", "hehehe", "huhu", "huuu", "ihh", "ehee",
        "takut", "seram", "nangis", "bibi", "tante",
        "big brother", "big sister", "cute", "pretty", "scary", "waaah"
    )

    private val adultMaleCues = listOf(
        "gue", "gw", "ane", "bro", "bung", "bang", "abang", "mas", "pak", "bapak",
        "tuan", "baginda", "raja", "pangeran", "komandan", "kapten", "bos", "ketua",
        "jenderal", "ksatria", "pendekar", "pria", "cowok", "lelaki", "laki-laki",
        "sialan", "brengsek", "bajingan",
        "sir", "mr", "king", "lord", "commander", "captain", "brother", "dude", "guy", "bastard", "damn"
    )

    private val adultFemaleCues = listOf(
        "nona", "nyonya", "putri", "ratu", "permaisuri", "dewi", "mbak", "neng", "teh", "teteh",
        "wanita", "gadis", "cewek", "perempuan", "sayang", "cinta", "suamiku", "istriku",
        "miss", "lady", "queen", "princess", "goddess", "madam", "sister", "darling", "dear"
    )

    private val narratorCues = listOf(
        "sementara itu", "di tempat lain", "beberapa saat", "keesokan hari",
        "keesokan harinya", "hari berikutnya", "pada akhirnya", "sebelumnya",
        "di masa lalu", "ketika itu", "tahun kemudian", "tahun lalu",
        "konon", "alkisah", "diceritakan", "meanwhile", "later", "that night",
        "the next day", "long ago", "once upon a time", "chapter", "bab",
        "episode", "narator", "narrator", "lokasi", "kota", "kerajaan",
        "sistem", "status", "quest", "skill", "level up", "warning", "alert"
    )

    private val continuationStarts = listOf(
        "dan ", "tapi ", "namun ", "karena ", "sebab ", "atau ", "lalu ", "kemudian ",
        "jadi ", "maka ", "and ", "but ", "so ", "then ", "because "
    )

    fun processBlocks(rawBlocks: List<OcrBlockItem>, rightToLeft: Boolean): List<OcrBlockItem> {
        val cleaned = rawBlocks.filter { isUsefulText(it.originalText) }
        if (cleaned.isEmpty()) return emptyList()

        val merged = mergeIntoBubbles(cleaned)
        val sorted = sortReadingOrder(merged, rightToLeft)
        return assignRolesAndClean(sorted)
    }

    /**
     * Pixel-proven balloon consolidation called AFTER BubbleInteriorAnalyzer detects exact enclosed walls:
     * guarantees 1 enclosed comic balloon ALWAYS becomes 1 single spoken character block without ever
     * splitting a single bubble across two speakers.
     */
    fun consolidateSameBalloonBlocks(blocks: List<OcrBlockItem>, rightToLeft: Boolean): List<OcrBlockItem> {
        if (blocks.size <= 1) return blocks
        val remaining = blocks.toMutableList()
        val consolidated = mutableListOf<OcrBlockItem>()

        while (remaining.isNotEmpty()) {
            var current = remaining.removeAt(0)
            var mergedAny = true
            while (mergedAny) {
                mergedAny = false
                val iter = remaining.iterator()
                while (iter.hasNext()) {
                    val cand = iter.next()
                    if (areInsideSameBalloon(current, cand)) {
                        val combinedText = if (cand.box.top >= current.box.top - 6f) {
                            "${current.originalText} ${cand.originalText}"
                        } else {
                            "${cand.originalText} ${current.originalText}"
                        }
                        current = current.copy(
                            originalText = rejoinBrokenHyphens(combinedText.replace(Regex("\\s+"), " ").trim()),
                            box = OcrBox(
                                left = min(current.box.left, cand.box.left),
                                top = min(current.box.top, cand.box.top),
                                right = max(current.box.right, cand.box.right),
                                bottom = max(current.box.bottom, cand.box.bottom)
                            ),
                            bubbleBox = OcrBox(
                                left = min(current.bubbleBox.left, cand.bubbleBox.left),
                                top = min(current.bubbleBox.top, cand.bubbleBox.top),
                                right = max(current.bubbleBox.right, cand.bubbleBox.right),
                                bottom = max(current.bubbleBox.bottom, cand.bubbleBox.bottom)
                            )
                        )
                        iter.remove()
                        mergedAny = true
                    }
                }
            }
            consolidated += current
        }
        val sorted = sortReadingOrder(consolidated, rightToLeft)
        return assignRolesAndClean(sorted)
    }

    private fun areInsideSameBalloon(a: OcrBlockItem, b: OcrBlockItem): Boolean {
        if (!a.isEnclosedBubble || !b.isEnclosedBubble) return false
        val interL = max(a.bubbleBox.left, b.bubbleBox.left)
        val interT = max(a.bubbleBox.top, b.bubbleBox.top)
        val interR = min(a.bubbleBox.right, b.bubbleBox.right)
        val interB = min(a.bubbleBox.bottom, b.bubbleBox.bottom)
        val iw = (interR - interL).coerceAtLeast(0f)
        val ih = (interB - interT).coerceAtLeast(0f)
        val interArea = iw * ih
        if (interArea <= 0f) return false

        val areaA = ((a.bubbleBox.right - a.bubbleBox.left) * (a.bubbleBox.bottom - a.bubbleBox.top)).coerceAtLeast(1f)
        val areaB = ((b.bubbleBox.right - b.bubbleBox.left) * (b.bubbleBox.bottom - b.bubbleBox.top)).coerceAtLeast(1f)
        val minArea = min(areaA, areaB)
        return interArea / minArea >= 0.32f
    }

    private fun assignRolesAndClean(sorted: List<OcrBlockItem>): List<OcrBlockItem> {

        val lineHeights = sorted.map { b ->
            val estLines = max(1, b.originalText.length / 18)
            ((b.box.bottom - b.box.top) / estLines.toFloat()).coerceAtLeast(12f)
        }.sorted()
        val medianLineH = lineHeights.getOrElse(lineHeights.size / 2) { 28f }.coerceAtLeast(16f)

        var lastNonNarratorRole = SpeakerRole.ADULT_MALE
        var previousCastRole = SpeakerRole.ADULT_FEMALE
        var lastCenterX = -1f
        var lastBottomY = -1f
        var lastZone: HorizontalZone? = null
        val zoneSpeakers = mutableMapOf<HorizontalZone, SpeakerRole>()

        return sorted.mapIndexed { idx, block ->
            val rawOriginal = block.originalText
            val cleanedTranslationInput = cleanForTranslation(rawOriginal)
            val normalizedSpeech = normalizeForSpeech(rawOriginal)
            val imgW = block.imageWidth.coerceAtLeast(1)
            val imgH = block.imageHeight.coerceAtLeast(1)
            val unitScale = min(imgW, imgH).toFloat().coerceAtLeast(400f)
            val panelGapThreshold = (unitScale * 0.085f).coerceIn(55f, 120f)
            val verticalGap = if (lastBottomY >= 0f) block.box.top - lastBottomY else 0f

            // Clear per-panel zone speaker memory when jumping to a new panel band
            if (verticalGap > panelGapThreshold * 1.45f) {
                zoneSpeakers.clear()
            }

            val centerX = (block.box.left + block.box.right) / 2f
            val normX = centerX / imgW.toFloat()
            val zone = when {
                normX < 0.39f -> HorizontalZone.LEFT
                normX > 0.61f -> HorizontalZone.RIGHT
                else -> HorizontalZone.CENTER
            }

            val estLines = max(1, normalizedSpeech.length / 18)
            val approxFontH = (block.box.bottom - block.box.top) / estLines.toFloat()

            val role = inferSpeakerRole(
                rawText = rawOriginal,
                normalizedText = normalizedSpeech,
                box = block.box,
                imgW = imgW,
                imgH = imgH,
                zone = zone,
                approxFontH = approxFontH,
                medianLineH = medianLineH,
                panelGapThreshold = panelGapThreshold,
                lastRole = lastNonNarratorRole,
                altRole = previousCastRole,
                lastZone = lastZone,
                zoneSpeakers = zoneSpeakers,
                lastCenterX = lastCenterX,
                lastBottomY = lastBottomY,
                index = idx
            )

            if (role != SpeakerRole.NARRATOR) {
                if (role != lastNonNarratorRole) {
                    previousCastRole = lastNonNarratorRole
                }
                lastNonNarratorRole = role
                lastZone = zone
                zoneSpeakers[zone] = role
                lastCenterX = centerX
                lastBottomY = block.box.bottom
            }

            block.copy(
                id = "bubble_$idx",
                originalText = cleanedTranslationInput,
                speakerRole = role
            )
        }.filter { it.originalText.isNotBlank() }
    }

    /**
     * Prepares OCR text for accurate translation without applying Indonesian slang expansion
     * or aggressive hyphen/stutter deletion onto English/foreign words.
     */
    fun cleanForTranslation(raw: String): String {
        var text = rejoinBrokenHyphens(IndonesianHumanizer.normalizeSourceForTranslation(raw))
        text = expandComicShorthands(text)
        if (text.isEmpty()) return ""

        text = text.replace(Regex("!{2,}"), "!")
            .replace(Regex("\\?{2,}"), "?")

        val letters = text.filter { it.isLetter() }
        val upperRatio = if (letters.isNotEmpty()) {
            letters.count { it.isUpperCase() }.toFloat() / letters.length
        } else 0f

        if (upperRatio > 0.72f && letters.length >= 3) {
            text = toNaturalSentenceCase(text)
        }
        return text.trim()
    }

    fun normalizeForSpeech(raw: String): String {
        var text = raw
            .replace("\r", " ")
            .replace("\n", " ")
            .replace(Regex("[|_~`^*•●■□◆◇]"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()

        if (text.isEmpty()) return ""

        // 1. Rejoin line-wrapped / broken syllable hyphens BEFORE speech (e.g. "ke-bera-daan" / "ke- bera- daan" -> "keberadaan")
        text = rejoinBrokenHyphens(text)

        // 2. Merge broken vertical single-letter runs ("S i a p a" -> "Siapa") so TTS never spells letter-by-letter
        text = mergeSpacedSingleLetters(text)

        // 3. Expand Indonesian comic scanlation reduplication numerals ("anak2" -> "anak-anak")
        text = text.replace(Regex("\\b([A-Za-z]{2,})2\\b")) { m ->
            "${m.groupValues[1]}-${m.groupValues[1]}"
        }

        // 4. Normalize elongated emotional screams cleanly without gibberish
        text = text.replace(Regex("([A-Za-z])\\1{2,}", RegexOption.IGNORE_CASE)) { m ->
            val ch = m.groupValues[1]
            "$ch$ch"
        }

        text = text.replace(Regex("!{2,}"), "!")
            .replace(Regex("\\?{2,}"), "?")
            .replace(Regex("\\.{4,}"), "...")

        // 5. Lowercase/sentence-case ALL CAPS words so Android TTS NEVER spells uppercase words letter-by-letter
        text = preventSpellingAllCaps(text)

        // 6. Expand broad comic/novel Indonesian vocabulary & shorthand
        text = expandComicShorthands(text)

        text = text.replace(Regex("\\s+"), " ").trim()

        if (text.isNotEmpty() && text.last() !in setOf('.', '!', '?', ',', ';')) {
            text = "$text."
        }
        return text
    }

    /**
     * Rejoins syllable-broken hyphenated words (e.g., "ke-bera-daan", "ke- bera- daan", "me-nyela-matkan",
     * stutter "k-kenapa" -> "kenapa") while keeping valid Indonesian kata ulang ("hati-hati", "tiba-tiba").
     */
    fun rejoinBrokenHyphens(input: String): String {
        if (!input.contains('-')) return input
        var text = input

        // Fix space-separated soft wrap hyphens inside words ("ke- bera- daan" -> "keberadaan")
        text = text.replace(Regex("([A-Za-z]{1,12})-\\s+([A-Za-z]{1,12})")) { m ->
            val left = m.groupValues[1]
            val right = m.groupValues[2]
            if (isValidIndonesianReduplication(left, right)) "$left-$right" else "$left$right"
        }

        // Fix chained multi-hyphen syllable tokens ("ke-bera-daan", "me-nye-la-mat-kan")
        text = text.replace(Regex("\\b[A-Za-z]+(?:-[A-Za-z]+)+\\b")) { m ->
            val token = m.value
            val parts = token.split('-')
            when {
                parts.size >= 3 -> parts.joinToString("")
                parts.size == 2 -> {
                    val left = parts[0]
                    val right = parts[1]
                    when {
                        // True repeated stutter on same initial letter ("k-kenapa" -> "kenapa", "t-tidak" -> "tidak")
                        left.length == 1 && right.isNotEmpty() && left[0].equals(right[0], ignoreCase = true) -> right
                        isValidIndonesianReduplication(left, right) -> token
                        else -> "$left$right"
                    }
                }
                else -> token
            }
        }
        return text
    }

    private fun isValidIndonesianReduplication(left: String, right: String): Boolean {
        val l = left.lowercase()
        val r = right.lowercase()
        if ("$l-$r" in preservedAsymmetricPairs) return true
        if (l in preservedHyphenPrefixes && r.length >= 3) return true
        // Kata ulang murni ("hati-hati", "tiba-tiba", "anak-anak", "sebentar-sebentar")
        if (l == r && l.length >= 2) return true
        // Affixed reduplication ("terburu-buru", "berjalan-jalan", "kemerah-merahan", "anak-anakan")
        if (l.length >= 3 && r.length >= 3 && (l.endsWith(r) || r.startsWith(l))) return true
        return false
    }

    private fun mergeSpacedSingleLetters(input: String): String {
        return input.replace(Regex("\\b([A-Za-z])(?:\\s+([A-Za-z])){2,}\\b")) { m ->
            m.value.replace(Regex("\\s+"), "")
        }
    }

    private fun preventSpellingAllCaps(input: String): String {
        val letters = input.filter { it.isLetter() }
        val upperRatio = if (letters.isNotEmpty()) {
            letters.count { it.isUpperCase() }.toFloat() / letters.length
        } else 0f

        var text = if (upperRatio > 0.65f && letters.length >= 2) {
            toNaturalSentenceCase(input)
        } else {
            input
        }

        // Even inside mixed-case dialogue, prevent standalone ALL CAPS words >= 2 chars ("DIA", "STOP", "APA") from being spelled
        text = text.replace(Regex("\\b[A-Z]{2,}\\b")) { m ->
            val w = m.value
            val low = w.lowercase()
            val mapped = indoShorthand[low]
            if (mapped != null) {
                mapped.replaceFirstChar { it.uppercase() }
            } else {
                low.replaceFirstChar { it.uppercase() }
            }
        }
        return text
    }

    private fun expandComicShorthands(input: String): String {
        if (input.isBlank()) return input
        val tokens = input.split(" ").map { token ->
            val leading = token.takeWhile { !it.isLetterOrDigit() }
            val trailing = token.takeLastWhile { !it.isLetterOrDigit() }
            val core = token.removePrefix(leading).removeSuffix(trailing)
            val lower = core.lowercase()

            val expanded = indoShorthand[lower]
            val finalCore = when {
                expanded != null -> {
                    if (core.firstOrNull()?.isUpperCase() == true) {
                        expanded.replaceFirstChar { it.uppercase() }
                    } else expanded
                }
                else -> core
            }
            "$leading$finalCore$trailing"
        }
        return tokens.joinToString(" ").replace(Regex("\\s+"), " ").trim()
    }

    private fun toNaturalSentenceCase(input: String): String {
        val lower = input.lowercase()
        val sb = StringBuilder(lower.length)
        var capitalizeNext = true
        for (ch in lower) {
            if (capitalizeNext && ch.isLetter()) {
                sb.append(ch.uppercaseChar())
                capitalizeNext = false
            } else {
                sb.append(ch)
                if (ch == '.' || ch == '!' || ch == '?') {
                    capitalizeNext = true
                }
            }
        }
        return sb.toString()
    }

    private fun isUsefulText(text: String): Boolean {
        val clean = text.trim()
        if (clean.isEmpty()) return false
        val lower = clean.lowercase()
        if (watermarkNoise.any { it in lower }) return false

        val alnum = clean.filter { it.isLetterOrDigit() }
        if (alnum.isEmpty()) return false
        if (alnum.length <= 2 && lower !in validShortWords && !alnum.all { it.isDigit() }) {
            return false
        }
        return true
    }

    private data class BubbleCluster(
        val block: OcrBlockItem,
        val lineCount: Int,
        val avgLineHeight: Float
    )

    private fun mergeIntoBubbles(blocks: List<OcrBlockItem>): List<OcrBlockItem> {
        if (blocks.size <= 1) return blocks
        val remaining = blocks.sortedBy { it.box.top }.map { blk ->
            val h = (blk.box.bottom - blk.box.top).coerceAtLeast(12f)
            val estLines = blk.originalText.count { it == '\n' } + 1
            BubbleCluster(
                block = blk,
                lineCount = estLines,
                avgLineHeight = (h / estLines).coerceAtLeast(12f)
            )
        }.toMutableList()
        val bubbles = mutableListOf<OcrBlockItem>()

        while (remaining.isNotEmpty()) {
            var current = remaining.removeAt(0)
            var mergedAny = true
            while (mergedAny) {
                mergedAny = false
                val iter = remaining.iterator()
                while (iter.hasNext()) {
                    val candidate = iter.next()
                    if (shouldMergeClusters(current, candidate, current.block.imageWidth)) {
                        val combinedText = if (candidate.block.box.top >= current.block.box.top - 4f) {
                            "${current.block.originalText} ${candidate.block.originalText}"
                        } else {
                            "${candidate.block.originalText} ${current.block.originalText}"
                        }
                        val totalLines = current.lineCount + candidate.lineCount
                        val weightedLineH = ((current.avgLineHeight * current.lineCount) +
                            (candidate.avgLineHeight * candidate.lineCount)) / totalLines.coerceAtLeast(1)
                        val mergedBlock = current.block.copy(
                            originalText = combinedText.replace(Regex("\\s+"), " ").trim(),
                            box = OcrBox(
                                left = min(current.block.box.left, candidate.block.box.left),
                                top = min(current.block.box.top, candidate.block.box.top),
                                right = max(current.block.box.right, candidate.block.box.right),
                                bottom = max(current.block.box.bottom, candidate.block.box.bottom)
                            )
                        )
                        current = BubbleCluster(
                            block = mergedBlock,
                            lineCount = totalLines,
                            avgLineHeight = weightedLineH
                        )
                        iter.remove()
                        mergedAny = true
                    }
                }
            }
            bubbles += current.block
        }
        return bubbles
    }

    private fun shouldMergeClusters(a: BubbleCluster, b: BubbleCluster, imgW: Int): Boolean {
        val lineRatio = max(a.avgLineHeight, b.avgLineHeight) / min(a.avgLineHeight, b.avgLineHeight).coerceAtLeast(1f)
        // Compare single-line font height instead of total multi-line box height so 2+4 line halves inside 1 balloon still merge
        if (lineRatio > 1.85f) return false

        val aBox = a.block.box
        val bBox = b.block.box
        val refLineH = (a.avgLineHeight + b.avgLineHeight) / 2f
        val verticalGap = max(0f, max(bBox.top - aBox.bottom, aBox.top - bBox.bottom))
        val maxLineGap = max(refLineH * 1.48f, 26f)
        if (verticalGap > maxLineGap) return false

        val aWidth = (aBox.right - aBox.left).coerceAtLeast(16f)
        val bWidth = (bBox.right - bBox.left).coerceAtLeast(16f)
        val overlapX = min(aBox.right, bBox.right) - max(aBox.left, bBox.left)
        val centerDistX = abs(((aBox.left + aBox.right) / 2f) - ((bBox.left + bBox.right) / 2f))
        val maxNearX = (imgW * 0.14f).coerceAtLeast(48f)

        return overlapX > min(aWidth, bWidth) * 0.08f || centerDistX < maxNearX
    }

    private fun inferSpeakerRole(
        rawText: String,
        normalizedText: String,
        box: OcrBox,
        imgW: Int,
        imgH: Int,
        zone: HorizontalZone,
        approxFontH: Float,
        medianLineH: Float,
        panelGapThreshold: Float,
        lastRole: SpeakerRole,
        altRole: SpeakerRole,
        lastZone: HorizontalZone?,
        zoneSpeakers: Map<HorizontalZone, SpeakerRole>,
        lastCenterX: Float,
        lastBottomY: Float,
        index: Int
    ): SpeakerRole {
        val trimmedRaw = rawText.trim()
        val lower = normalizedText.lowercase()
        val plainWords = lower.split(Regex("[^a-z0-9]+")).filter { it.isNotBlank() }.toSet()
        val hyphenWords = lower.split(Regex("[^a-z0-9-]+")).filter { it.isNotBlank() }.toSet()

        fun matchCue(cue: String): Boolean {
            return if (" " in cue) {
                Regex("(?<![a-z0-9])${Regex.escape(cue)}(?![a-z0-9])").containsMatchIn(lower)
            } else {
                cue in plainWords || cue in hyphenWords
            }
        }

        fun score(cues: List<String>): Int = cues.count { matchCue(it) }

        val boxW = (box.right - box.left).coerceAtLeast(1f)
        val boxH = (box.bottom - box.top).coerceAtLeast(1f)
        val widthRatio = boxW / imgW.toFloat()
        val aspectRatio = boxW / boxH
        val hasConversationalPunct = "?" in trimmedRaw || "!" in trimmedRaw || "aku" in plainWords || "kamu" in plainWords

        // 1. Narrator captions & rectangular storytelling boxes
        val isBracketBox = (trimmedRaw.startsWith("[") && trimmedRaw.endsWith("]")) ||
            (trimmedRaw.startsWith("(") && trimmedRaw.endsWith(")"))
        val isEdgeCaptionStrip = widthRatio > 0.50f &&
            (box.left < imgW * 0.10f || box.right > imgW * 0.90f) &&
            !hasConversationalPunct &&
            (aspectRatio > 3.2f || normalizedText.length > 36)

        if (score(narratorCues) > 0 || isBracketBox || isEdgeCaptionStrip) {
            return SpeakerRole.NARRATOR
        }

        // 2. Monster / Demon / Threatening roar dialogue
        val rawLetters = rawText.filter { it.isLetter() }
        val rawUpperRatio = if (rawLetters.isNotEmpty()) {
            rawLetters.count { it.isUpperCase() }.toFloat() / rawLetters.length
        } else 0f
        val exclamationCount = rawText.count { it == '!' }
        val isOversizedFont = approxFontH >= medianLineH * 1.45f
        val monsterDirect = score(monsterCues)
        val monsterAggressive = score(monsterAggressiveCues)
        if (monsterDirect >= 1 || (isOversizedFont && exclamationCount >= 2 && monsterAggressive >= 1 && rawUpperRatio > 0.8f)) {
            return SpeakerRole.MONSTER
        }

        // 3. Elder (Orangtua)
        val elderScore = score(elderCues)
        if (elderScore > 0) {
            return SpeakerRole.ELDER
        }

        // 4. Child Boy vs Child Girl
        val boyScore = score(boyCues)
        val girlScore = score(girlCues)
        if (boyScore > 0 || girlScore > 0) {
            return when {
                boyScore > girlScore -> SpeakerRole.BOY
                girlScore > boyScore -> SpeakerRole.GIRL
                zone == HorizontalZone.RIGHT -> SpeakerRole.GIRL
                lastRole == SpeakerRole.BOY -> SpeakerRole.GIRL
                else -> SpeakerRole.BOY
            }
        }

        // 5. Adult Male vs Adult Female explicit dialogue context
        val maleScore = score(adultMaleCues)
        val femaleScore = score(adultFemaleCues)
        if (maleScore > femaleScore) return SpeakerRole.ADULT_MALE
        if (femaleScore > maleScore) return SpeakerRole.ADULT_FEMALE

        // 6. Balloon-position & panel-aware speaker alternation
        if (index == 0 || lastCenterX < 0f) {
            // Left bubbles start Male by default, Right bubbles start Female to establish side pairing
            return if (zone == HorizontalZone.RIGHT) SpeakerRole.ADULT_FEMALE else SpeakerRole.ADULT_MALE
        }

        val centerX = (box.left + box.right) / 2f
        val verticalGap = box.top - lastBottomY
        val horizontalShift = abs(centerX - lastCenterX) > (imgW * 0.14f)
        val sameLaneTightStack = verticalGap < panelGapThreshold * 0.55f &&
            (zone == lastZone || abs(centerX - lastCenterX) <= imgW * 0.12f)
        val startsWithContinuation = continuationStarts.any { lower.startsWith(it) }

        if (sameLaneTightStack || (startsWithContinuation && !horizontalShift)) {
            return lastRole
        }

        val crossedZone = lastZone != null && zone != lastZone
        val newPanelTurn = verticalGap >= panelGapThreshold

        if (crossedZone && zoneSpeakers.containsKey(zone)) {
            val rememberedRole = zoneSpeakers[zone]
            if (rememberedRole != null && rememberedRole != lastRole) {
                return rememberedRole
            }
        }

        if (horizontalShift || crossedZone || newPanelTurn) {
            // If 3 distinct zones appear inside one panel band, bring in a 3rd distinct voice (Boy/Girl/Elder)
            if (!newPanelTurn && zone == HorizontalZone.CENTER && zoneSpeakers.size >= 2) {
                val thirdVoice = listOf(SpeakerRole.BOY, SpeakerRole.GIRL, SpeakerRole.ELDER)
                    .firstOrNull { it != lastRole && it != altRole }
                if (thirdVoice != null) return thirdVoice
            }
            return alternateCounterRole(lastRole, altRole)
        }

        return lastRole
    }

    private fun alternateCounterRole(current: SpeakerRole, previousOther: SpeakerRole): SpeakerRole {
        if (previousOther != current && previousOther != SpeakerRole.NARRATOR) {
            return previousOther
        }
        return when (current) {
            SpeakerRole.ADULT_MALE, SpeakerRole.YOUNG_MAN, SpeakerRole.VILLAIN_MALE -> SpeakerRole.YOUNG_WOMAN
            SpeakerRole.ADULT_FEMALE, SpeakerRole.YOUNG_WOMAN, SpeakerRole.CUTE_GIRL -> SpeakerRole.YOUNG_MAN
            SpeakerRole.BOY -> SpeakerRole.GIRL
            SpeakerRole.GIRL -> SpeakerRole.BOY
            SpeakerRole.ELDER -> SpeakerRole.ADULT_MALE
            SpeakerRole.ELDER_FEMALE -> SpeakerRole.ADULT_FEMALE
            SpeakerRole.MONSTER -> SpeakerRole.ADULT_FEMALE
            SpeakerRole.SYSTEM_AI, SpeakerRole.NARRATOR -> SpeakerRole.YOUNG_MAN
        }
    }

    private fun sortReadingOrder(blocks: List<OcrBlockItem>, rightToLeft: Boolean): List<OcrBlockItem> {
        if (blocks.size <= 1) return blocks

        // Strict Top-to-Bottom ordering: two bubbles share a horizontal row ONLY when vertically overlapping >= 45%
        val sortedByTop = blocks.sortedBy { it.bubbleBox.top }
        val bands = mutableListOf<MutableList<OcrBlockItem>>()

        for (block in sortedByTop) {
            val lastBand = bands.lastOrNull()
            if (lastBand == null) {
                bands += mutableListOf(block)
            } else {
                val anchor = lastBand.first().bubbleBox
                val aH = (anchor.bottom - anchor.top).coerceAtLeast(12f)
                val bH = (block.bubbleBox.bottom - block.bubbleBox.top).coerceAtLeast(12f)
                val overlapY = min(block.bubbleBox.bottom, anchor.bottom) - max(block.bubbleBox.top, anchor.top)
                val sideBySide = overlapY >= min(aH, bH) * 0.45f &&
                    abs(block.bubbleBox.top - anchor.top) <= min(aH, bH) * 0.40f
                if (sideBySide) {
                    lastBand += block
                } else {
                    bands += mutableListOf(block)
                }
            }
        }

        return bands.flatMap { band ->
            if (rightToLeft) {
                band.sortedWith(compareByDescending<OcrBlockItem> { it.bubbleBox.right }.thenBy { it.bubbleBox.top })
            } else {
                band.sortedWith(compareBy<OcrBlockItem> { it.bubbleBox.left }.thenBy { it.bubbleBox.top })
            }
        }
    }
}
