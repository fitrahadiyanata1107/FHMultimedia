package com.fh.multimedia.ai

import java.util.Locale

enum class TranslationDomain {
    COMIC_DIALOGUE,
    VIDEO_SUBTITLE,
    NOVEL_PROSE
}

/**
 * Post-translation linguistic & discourse naturalizer that converts literal machine translations
 * into fluid, human-sounding Bahasa Indonesia tailored for comic speech bubbles, video subtitles,
 * and light novel prose.
 */
object IndonesianHumanizer {

    private data class PhraseRule(
        val regex: Regex,
        val replacement: String
    )

    // Pre-translation English comic OCR cleanup rules (fixes stretched words like SOOO-NNN -> SON)
    private val validDoubleLetterWords = setOf(
        "all", "ball", "bell", "bless", "blood", "book", "boom", "boss", "call", "cool",
        "deep", "door", "doom", "egg", "fall", "feel", "feet", "fill", "floor", "food",
        "fool", "free", "full", "good", "guess", "hell", "keep", "kill", "kiss", "less",
        "look", "loss", "mass", "meet", "miss", "moon", "need", "odd", "off", "pass",
        "poor", "puff", "room", "see", "sell", "sleep", "small", "soon", "speed", "spell",
        "steel", "still", "stuff", "sweet", "tall", "tell", "too", "tree", "wall", "well",
        "wheel", "will", "yell"
    )

    /**
     * Normalizes stretched comic screams & noisy OCR artifacts BEFORE sending to MT
     * so words like "SOOO-NNN!!*" become "SON!!" -> "NAK!!" instead of gibberish like "Jadi00nn!".
     */
    fun normalizeSourceForTranslation(raw: String): String {
        var text = raw
            .replace("\r", " ")
            .replace(Regex("-\\s*\\n\\s*"), "")
            .replace("\n", " ")
            .replace(Regex("[|_~`^•●■□◆◇]"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
        if (text.isEmpty()) return ""

        // Repair common comic sans-serif OCR lookalikes (e.g., S0N -> SON, F1GHT -> FIGHT, 5TOP -> STOP)
        text = fixOcrLookalikeTypos(text)

        // Strip trailing footnote marker asterisks stuck right after punctuation (e.g. "SOON!!*" -> "SOON!!")
        text = text.replace(Regex("([!?.,])\\*+"), "$1")

        // Smart letter-stretch reduction per Latin token
        text = text.replace(Regex("\\b[A-Za-z]{4,}\\b")) { match ->
            val word = match.value
            if (!Regex("([A-Za-z])\\1{2,}", RegexOption.IGNORE_CASE).containsMatchIn(word)) {
                return@replace word
            }
            val collapsedToOne = word.replace(Regex("([A-Za-z])\\1+", RegexOption.IGNORE_CASE), "$1")
            val collapsedToTwo = word.replace(Regex("([A-Za-z])\\1{2,}", RegexOption.IGNORE_CASE), "$1$1")
            val singleTriples = word.replace(Regex("([A-Za-z])\\1{2,}", RegexOption.IGNORE_CASE), "$1")
            val best = when {
                collapsedToTwo.lowercase() in validDoubleLetterWords -> collapsedToTwo
                singleTriples.lowercase().endsWith("n") && singleTriples.length in 3..7 -> {
                    // e.g. "SOOONNN" -> singleTriples="SON" / "WAaaait" -> "Wait"
                    collapsedToOne.takeIf { it.length >= 2 } ?: singleTriples
                }
                else -> singleTriples
            }
            // Keep capitalization pattern nicely (avoid ALL CAPS confusion in Google Translate)
            if (word.all { !it.isLetter() || it.isUpperCase() } && best.length > 2) {
                best.lowercase().replaceFirstChar { it.titlecase(Locale.US) }
            } else {
                best
            }
        }

        // Handle structured RPG status lines gracefully ("NAME: SON CLASS: VILLAGER LV. 1")
        if (text.all { !it.isLetter() || it.isUpperCase() } && text.length > 10) {
            text = text.lowercase().replaceFirstChar { it.titlecase(Locale.US) }
        }
        return text
    }

    private fun fixOcrLookalikeTypos(input: String): String {
        return input.replace(Regex("\\b[A-Za-z0-9|@$]{2,}\\b")) { m ->
            val w = m.value
            val hasLetter = w.any { it.isLetter() }
            if (!hasLetter) return@replace w
            val pureVersion = Regex("""^(?:[vV]?\d+[A-Za-z]?|\d+(?:st|nd|rd|th))$""")
            if (pureVersion.matches(w)) return@replace w
            val sb = StringBuilder(w.length)
            for (i in w.indices) {
                val c = w[i]
                val prevLetter = i > 0 && w[i - 1].isLetter()
                val nextLetter = i + 1 < w.length && w[i + 1].isLetter()
                val isUpperWord = w.count { it.isUpperCase() } >= w.count { it.isLowerCase() }
                val fixed = when {
                    c == '0' && (prevLetter || nextLetter) -> if (isUpperWord) 'O' else 'o'
                    c == '1' && prevLetter && nextLetter -> if (isUpperWord) 'I' else 'l'
                    c == '5' && prevLetter && nextLetter && isUpperWord -> 'S'
                    c == '|' -> if (i == 0 && (nextLetter || w.length == 1)) 'I' else 'l'
                    c == '$' && (prevLetter || nextLetter) -> if (isUpperWord) 'S' else 's'
                    else -> c
                }
                sb.append(fixed)
            }
            sb.toString()
        }
    }

    private val dialogueIdiomRules = listOf(
        // Awkward literal calques -> natural Indonesian comic/subtitle voice
        PhraseRule(Regex("""\bapa neraka\b""", RegexOption.IGNORE_CASE), "apa-apaan"),
        PhraseRule(Regex("""\bdi neraka apa\b""", RegexOption.IGNORE_CASE), "apa-apaan"),
        PhraseRule(Regex("""\bapa sih yang\b""", RegexOption.IGNORE_CASE), "apa yang"),
        PhraseRule(Regex("""\bapakah kamu sedang bercanda\b""", RegexOption.IGNORE_CASE), "kau bercanda ya"),
        PhraseRule(Regex("""\bapakah anda sedang bercanda\b""", RegexOption.IGNORE_CASE), "kau bercanda ya"),
        PhraseRule(Regex("""\bkamu pasti bercanda\b""", RegexOption.IGNORE_CASE), "yang bener aja"),
        PhraseRule(Regex("""\banda pasti bercanda\b""", RegexOption.IGNORE_CASE), "jangan bercanda"),
        PhraseRule(Regex("""\bapakah (?:kamu|anda) serius\b""", RegexOption.IGNORE_CASE), "kau serius"),
        PhraseRule(Regex("""\bdengan serius\?!""", RegexOption.IGNORE_CASE), "seriusan?!"),
        PhraseRule(Regex("""\btidak ada jalan[!.]*""", RegexOption.IGNORE_CASE), "nggak mungkin!"),
        PhraseRule(Regex("""\btidak mungkin itu terjadi\b""", RegexOption.IGNORE_CASE), "mana mungkin"),
        PhraseRule(Regex("""\btidak mungkin\b""", RegexOption.IGNORE_CASE), "nggak mungkin"),
        PhraseRule(Regex("""\bapakah (?:kamu|anda) baik-baik saja\b""", RegexOption.IGNORE_CASE), "kau baik-baik saja"),
        PhraseRule(Regex("""\b(?:saya|aku) baik-baik saja\b""", RegexOption.IGNORE_CASE), "aku nggak apa-apa"),
        PhraseRule(Regex("""\btinggalkan (?:saya|aku) sendiri\b""", RegexOption.IGNORE_CASE), "jangan ganggu aku"),
        PhraseRule(Regex("""\bbiarkan (?:saya|aku) pergi\b""", RegexOption.IGNORE_CASE), "lepaskan aku"),
        PhraseRule(Regex("""\bini buruk\b""", RegexOption.IGNORE_CASE), "gawat"),
        PhraseRule(Regex("""\bini sangat buruk\b""", RegexOption.IGNORE_CASE), "gawat sekali"),
        PhraseRule(Regex("""\btunggu sebentar\b""", RegexOption.IGNORE_CASE), "tunggu dulu"),
        PhraseRule(Regex("""\btutup mulutmu\b""", RegexOption.IGNORE_CASE), "diam kau"),
        PhraseRule(Regex("""\btutup mulut\b""", RegexOption.IGNORE_CASE), "diam"),
        PhraseRule(Regex("""\bpersetan dengan\b""", RegexOption.IGNORE_CASE), "sialan"),
        PhraseRule(Regex("""\bkamu telah mati\b""", RegexOption.IGNORE_CASE), "habis kau"),
        PhraseRule(Regex("""\banda telah mati\b""", RegexOption.IGNORE_CASE), "habis kau"),
        PhraseRule(Regex("""\bkau sudah mati\b""", RegexOption.IGNORE_CASE), "habis kau"),
        PhraseRule(Regex("""\bkita sudah mati\b""", RegexOption.IGNORE_CASE), "habislah kita"),
        PhraseRule(Regex("""\bambil ini[!.]*""", RegexOption.IGNORE_CASE), "rasakan ini!"),
        PhraseRule(Regex("""\bseperti yang diharapkan\b""", RegexOption.IGNORE_CASE), "sudah kuduga"),
        PhraseRule(Regex("""\btidak peduli apa\b""", RegexOption.IGNORE_CASE), "bagaimanapun juga"),
        PhraseRule(Regex("""\btidak masalah\b""", RegexOption.IGNORE_CASE), "nggak masalah"),
        PhraseRule(Regex("""\bmaafkan aku\b""", RegexOption.IGNORE_CASE), "maafkan aku"),
        PhraseRule(Regex("""\blakukan yang terbaik\b""", RegexOption.IGNORE_CASE), "berjuanglah"),
        PhraseRule(Regex("""\bapa yang terjadi\b""", RegexOption.IGNORE_CASE), "ada apa ini"),
        PhraseRule(Regex("""\bmengapa kamu melakukan\b""", RegexOption.IGNORE_CASE), "kenapa kau melakukan"),
        PhraseRule(Regex("""\bmengapa kau\b""", RegexOption.IGNORE_CASE), "kenapa kau"),
        PhraseRule(Regex("""\bmengapa kamu\b""", RegexOption.IGNORE_CASE), "kenapa kamu"),
        PhraseRule(Regex("""\bapakah itu benar\b""", RegexOption.IGNORE_CASE), "benarkah itu"),

        // RPG / Fantasy / Isekai / Manhwa common MT fixes
        PhraseRule(Regex("""\blendir hijau\b""", RegexOption.IGNORE_CASE), "Slime Hijau"),
        PhraseRule(Regex("""\blendir\b""", RegexOption.IGNORE_CASE), "Slime"),
        PhraseRule(Regex("""\bpenjara bawah tanah\b""", RegexOption.IGNORE_CASE), "Dungeon"),
        PhraseRule(Regex("""\btingkat (\d+)\b""", RegexOption.IGNORE_CASE), "Lv. $1"),
        PhraseRule(Regex("""\blevel atas\b""", RegexOption.IGNORE_CASE), "Level Up"),
        PhraseRule(Regex("""\bnama\s*:\s*anak kelas\s*:\s*penduduk desa\b""", RegexOption.IGNORE_CASE), "Nama: Anak • Kelas: Penduduk Desa"),
        PhraseRule(Regex("""\bnama\s*:\s*ayah kelas\s*:\s*penduduk desa\b""", RegexOption.IGNORE_CASE), "Nama: Ayah • Kelas: Penduduk Desa"),

        // Over-literal "sedang", "adalah seorang/sebuah" smoothing
        PhraseRule(Regex("""\b(?:aku|kau|dia|mereka|kita) adalah (?:seorang|sebuah|seekor) \b""", RegexOption.IGNORE_CASE), ""),
        PhraseRule(Regex("""\bini adalah \b""", RegexOption.IGNORE_CASE), "ini "),
        PhraseRule(Regex("""\bitu adalah \b""", RegexOption.IGNORE_CASE), "itu "),
        PhraseRule(Regex("""\bsedang melakukan apa\b""", RegexOption.IGNORE_CASE), "lagi ngapain"),
        PhraseRule(Regex("""\bapa yang sedang (kau|kamu) lakukan\b""", RegexOption.IGNORE_CASE), "apa yang $1 lakukan"),
        PhraseRule(Regex("""\bsedang (pergi|datang|berlari|tidur|makan|menangis|melihat|mencari|menunggu)\b""", RegexOption.IGNORE_CASE), "$1")
    )

    private val formalHints = listOf(
        "yang mulia", "baginda", "paduka", "tuanku", "yang terhormat", "rapat", "perusahaan", "kantor", "hukum"
    )

    fun humanize(
        rawTranslation: String,
        sourceOriginal: String,
        targetLang: String,
        domain: TranslationDomain = TranslationDomain.COMIC_DIALOGUE
    ): String {
        val clean = rawTranslation.trim()
        if (clean.isEmpty()) return ""
        if (!targetLang.take(2).equals("id", ignoreCase = true)) {
            return clean
        }

        // Special case for stretched "SON" comic bubble if literal MT still produced "Jadi..."
        val srcLow = sourceOriginal.lowercase()
        if ((srcLow.contains("sooo") || srcLow.contains("sooon")) &&
            (clean.lowercase().startsWith("jadi") || clean.lowercase().contains("segera"))
        ) {
            return "NAAAK!!"
        }

        var result = DialogueNormalizer.rejoinBrokenHyphens(clean)

        // 1. Apply domain natural Indonesian idiom & grammar rules
        for (rule in dialogueIdiomRules) {
            result = rule.regex.replace(result, rule.replacement)
        }

        // 2. Pronoun & register humanization for non-formal comics & subtitles
        val isFormal = formalHints.any { result.lowercase().contains(it) }
        if (!isFormal && domain != TranslationDomain.NOVEL_PROSE) {
            result = result
                .replace(Regex("""\bSaya\b"""), "Aku")
                .replace(Regex("""\bsaya\b"""), "aku")
                .replace(Regex("""\bAnda semua\b"""), "Kalian")
                .replace(Regex("""\banda semua\b"""), "kalian")
                .replace(Regex("""\bAnda\b"""), "Kau")
                .replace(Regex("""\banda\b"""), "kau")
                .replace(Regex("""\bmilikmu\b""", RegexOption.IGNORE_CASE), "punyamu")
                .replace(Regex("""\bmilikku\b""", RegexOption.IGNORE_CASE), "punyaku")
                .replace(Regex("""\bTidak!\b"""), "Jangan!")
        } else if (!isFormal && domain == TranslationDomain.NOVEL_PROSE) {
            // Novel dialogue inside quotes sounds much better with Aku/Kau while preserving clean prose
            result = result
                .replace(Regex("""\bAnda semua\b"""), "Kalian")
                .replace(Regex("""\banda semua\b"""), "kalian")
                .replace(Regex("""\bAnda\b"""), "Kau")
                .replace(Regex("""\banda\b"""), "kau")
        }

        // 3. Clean spacing and sentence capitalization
        result = result
            .replace(Regex("\\s+([,!?;:])"), "$1")
            .replace(Regex("\\s+\\."), ".")
            .replace(Regex("\\s{2,}"), " ")
            .trim()

        if (result.isNotEmpty() && result[0].isLowerCase()) {
            result = result.replaceFirstChar { it.titlecase(Locale("id", "ID")) }
        }
        return result
    }
}
