package com.fh.multimedia.ai

import com.google.mlkit.nl.languageid.LanguageIdentification
import com.google.mlkit.nl.languageid.LanguageIdentificationOptions
import kotlinx.coroutines.tasks.await

/**
 * Adaptive hybrid language detector combining on-device Google ML Kit neural Language Identification,
 * Unicode script profiling (JA/KO/ZH), and Indonesian comic/novel domain lexical scoring.
 *
 * Prevents already-Indonesian comics and novels from ever being re-translated into awkward Indonesian,
 * even when source/chapter language metadata is missing or mislabeled.
 */
object LanguageDetector {

    private val identifier by lazy {
        LanguageIdentification.getClient(
            LanguageIdentificationOptions.Builder()
                .setConfidenceThreshold(0.32f)
                .build()
        )
    }

    private val indonesianMarkers = setOf(
        "aku", "kamu", "kau", "dia", "kita", "kami", "mereka", "kalian",
        "gue", "gw", "gua", "lo", "lu", "elu", "ane", "saya", "anda",
        "yang", "dan", "atau", "tapi", "tetapi", "namun", "karena", "sebab",
        "jika", "kalau", "bila", "saat", "ketika", "waktu", "sementara", "lalu",
        "kemudian", "akhirnya", "dengan", "untuk", "buat", "dari", "pada", "dalam",
        "tidak", "nggak", "enggak", "gak", "ga", "tdk", "bukan", "belum", "sudah", "udah",
        "bisa", "dapat", "akan", "mau", "ingin", "harus", "mesti", "perlu", "boleh", "jangan",
        "ayo", "mari", "tolong", "maaf", "terima", "kasih", "makasih", "sial", "sialan", "gawat",
        "apa", "siapa", "kapan", "dimana", "mana", "kenapa", "mengapa", "bagaimana", "gimana",
        "ini", "itu", "sini", "situ", "sana", "saja", "aja", "banget", "sekali", "sangat",
        "terlalu", "cukup", "hanya", "cuma", "masih", "sedang", "lagi", "terus", "jadi",
        "memang", "emang", "pasti", "tentu", "mungkin", "bener", "benar", "salah", "bohong",
        "tuan", "nona", "nyonya", "baginda", "pangeran", "putri", "raja", "ratu",
        "kakek", "nenek", "ayah", "ibu", "kakak", "adik", "abang", "mas", "mbak", "pak", "bu",
        "lihat", "dengar", "tahu", "tau", "mengerti", "paham", "pikir", "rasa", "bilang", "kata",
        "mati", "hidup", "bunuh", "serang", "kabur", "lari", "tunggu", "henti", "berhenti",
        "hebat", "keren", "kuat", "lemah", "cepat", "lambat", "besar", "kecil", "banyak", "semua",
        "dong", "sih", "kok", "deh", "nih", "tuh", "lah", "kah", "pun", "wah", "wih", "aduh", "waduh",
        "dunia", "kekuatan", "pedang", "sihir", "naga", "iblis", "manusia", "orang", "anak",
        "penduduk", "desa", "keluarga", "hati", "seperti", "oleh", "tentang", "atas", "bawah",
        "sekarang", "nanti", "tadi", "besok", "kemarin", "hari", "malam", "pagi", "siap", "hampir"
    )

    private val malayDistinctMarkers = setOf(
        "awak", "encik", "cik", "macam", "takde", "korang", "diorang", "kereta api", "budak"
    )

    private val englishMarkers = setOf(
        "the", "is", "are", "was", "were", "am", "be", "been", "being",
        "have", "has", "had", "do", "does", "did", "don't", "didn't", "doesn't",
        "will", "would", "shall", "should", "can", "could", "can't", "won't", "may", "might", "must",
        "you", "your", "you're", "i", "i'm", "i'll", "i've", "my", "me", "we", "our", "they", "their",
        "he", "his", "him", "she", "her", "it", "its", "it's", "this", "that", "these", "those",
        "what", "which", "who", "whom", "where", "when", "why", "how",
        "with", "from", "for", "about", "into", "through", "between", "under", "over",
        "not", "no", "yes", "wait", "stop", "run", "kill", "die", "help", "please", "sorry", "thank",
        "thanks", "because", "though", "although", "while", "before", "after", "already", "never",
        "nothing", "something", "everything", "someone", "anyone", "everyone", "really", "actually",
        "gonna", "wanna", "gotta", "hey", "damn", "bastard", "idiot", "shut", "move", "fight",
        "power", "world", "father", "mother", "brother", "sister", "villager", "slime", "class", "name"
    )

    fun detectScriptLanguage(text: String): String? {
        if (text.isBlank()) return null
        var kana = 0
        var hangul = 0
        var cjk = 0
        var latin = 0
        for (ch in text) {
            val code = ch.code
            when {
                code in 0x3040..0x30FF || code in 0x31F0..0x31FF -> kana++
                code in 0xAC00..0xD7AF || code in 0x1100..0x11FF || code in 0x3130..0x318F -> hangul++
                code in 0x4E00..0x9FFF || code in 0x3400..0x4DBF -> cjk++
                ch in 'A'..'Z' || ch in 'a'..'z' -> latin++
            }
        }
        return when {
            kana >= 1 || (cjk >= 2 && kana + cjk > latin && hangul == 0 && looksJapaneseHint(text, kana, cjk)) -> "ja"
            hangul >= 1 && hangul >= cjk -> "ko"
            cjk >= 2 && kana == 0 && hangul == 0 -> "zh"
            else -> null
        }
    }

    private fun looksJapaneseHint(text: String, kana: Int, cjk: Int): Boolean {
        if (kana > 0) return true
        // Kanji-only short line without Chinese punctuation often shares CJK; default CJK-only to zh
        return text.contains('の') || text.contains('っ') || text.contains('ん')
    }

    fun hasForeignNonLatinScript(text: String): Boolean {
        return text.any { ch ->
            val c = ch.code
            c in 0x3040..0x30FF || // Hiragana/Katakana
                c in 0xAC00..0xD7AF || // Hangul
                c in 0x4E00..0x9FFF || // CJK Unified
                c in 0x0400..0x04FF || // Cyrillic
                c in 0x0600..0x06FF || // Arabic
                c in 0x0E00..0x0E7F    // Thai
        }
    }

    fun scoreIndonesianLexicon(text: String): Int {
        val tokens = tokenizeWords(text)
        if (tokens.isEmpty()) return 0
        var score = 0
        for (w in tokens) {
            if (w in indonesianMarkers) score += 2
            else if (w.length >= 6 && (
                    w.startsWith("meng") || w.startsWith("meny") || w.startsWith("ber") ||
                        w.startsWith("ter") || w.endsWith("nya") || w.endsWith("kan")
                    ) && w !in englishMarkers
            ) {
                score += 1
            }
        }
        return score
    }

    fun scoreEnglishLexicon(text: String): Int {
        val tokens = tokenizeWords(text)
        if (tokens.isEmpty()) return 0
        var score = 0
        for (w in tokens) {
            if (w in englishMarkers) score += 2
            else if (w.length >= 5 && (
                    w.endsWith("ing") || w.endsWith("tion") || w.endsWith("ment") ||
                        w.endsWith("ness") || w.endsWith("'s") || w.endsWith("n't") || w.endsWith("'ll")
                    ) && w !in indonesianMarkers
            ) {
                score += 1
            }
        }
        return score
    }

    private fun tokenizeWords(text: String): List<String> {
        return Regex("[a-zA-Z'’-]{2,}")
            .findAll(text.lowercase())
            .map { it.value.replace("’", "'") }
            .toList()
    }

    suspend fun detectLanguage(text: String, hintLang: String? = null): String {
        val clean = text.trim()
        if (clean.isEmpty()) return hintLang?.take(2)?.lowercase() ?: "und"

        detectScriptLanguage(clean)?.let { return it }

        val idScore = scoreIndonesianLexicon(clean)
        val enScore = scoreEnglishLexicon(clean)

        val possible = runCatching {
            identifier.identifyPossibleLanguages(clean).await()
        }.getOrDefault(emptyList())

        val topTag = possible.firstOrNull()?.languageTag?.lowercase()
        val topConf = possible.firstOrNull()?.confidence ?: 0f
        val idCandidate = possible.firstOrNull {
            it.languageTag.equals("id", ignoreCase = true) || it.languageTag.equals("ms", ignoreCase = true)
        }

        if (idScore >= 2 && idScore >= enScore) {
            return "id"
        }
        if (idCandidate != null && idCandidate.confidence >= 0.38f && enScore <= idScore + 1) {
            val hasMalayDistinct = tokenizeWords(clean).any { it in malayDistinctMarkers }
            return if (hasMalayDistinct && idCandidate.languageTag.equals("ms", true) && idScore == 0) "ms" else "id"
        }
        if (enScore >= 2 && enScore > idScore) {
            return "en"
        }
        if (!topTag.isNullOrBlank() && topTag != "und" && topConf >= 0.45f) {
            if (topTag == "ms" && idScore >= 1) return "id"
            return topTag.take(2)
        }
        if (!hintLang.isNullOrBlank() && hintLang != "und" && hintLang != "all") {
            return hintLang.take(2).lowercase()
        }
        return "und"
    }

    suspend fun detectPageLanguage(
        texts: List<String>,
        chapterLangHint: String? = null
    ): String {
        val nonEmpty = texts.map { it.trim() }.filter { it.isNotEmpty() }
        if (nonEmpty.isEmpty()) return chapterLangHint?.take(2)?.lowercase() ?: "und"

        val corpus = nonEmpty.joinToString(" . ").take(2500)
        detectScriptLanguage(corpus)?.let { return it }

        val idScore = scoreIndonesianLexicon(corpus)
        val enScore = scoreEnglishLexicon(corpus)
        val hintNorm = chapterLangHint?.take(2)?.lowercase()

        // Strong metadata + lexical harmony check:
        if (hintNorm == "id" && enScore <= idScore + 2) {
            return "id"
        }

        val mlLang = detectLanguage(corpus, chapterLangHint)
        return when {
            idScore >= 3 && idScore > enScore -> "id"
            mlLang == "id" || (mlLang == "ms" && enScore <= idScore) -> "id"
            enScore >= 3 && enScore > idScore + 1 -> "en"
            mlLang != "und" -> mlLang
            !hintNorm.isNullOrBlank() -> hintNorm
            else -> "und"
        }
    }

    /**
     * Returns true when a block/paragraph should NOT be translated because it is already
     * in [targetLang] (or is pure punctuation/short SFX like "..." / "Lv. 99" / "OK!").
     */
    suspend fun shouldSkipTranslation(
        text: String,
        targetLang: String,
        pageDetectedLang: String? = null
    ): Boolean {
        val clean = text.trim()
        if (clean.isEmpty()) return true
        val target = targetLang.take(2).lowercase()

        // Never skip if non-Latin foreign script exists and target is Indonesian/English/Malay
        if (hasForeignNonLatinScript(clean)) {
            return when (detectScriptLanguage(clean)) {
                target -> true
                else -> false
            }
        }

        val lettersOnly = clean.filter { it.isLetter() }
        if (lettersOnly.length <= 2) return true

        // Short numeric / RPG stat token or pure uppercase interjection like "OK", "LV.99", "BAM!"
        if (Regex("""^(?:lv\.?\s*\d+|hp|mp|exp|ok|okay|boss|sfx|chapter\s*\d+|bab\s*\d+)$""", RegexOption.IGNORE_CASE).matches(clean)) {
            return true
        }

        val idScore = scoreIndonesianLexicon(clean)
        val enScore = scoreEnglishLexicon(clean)

        if (target == "id") {
            // If this bubble clearly has Indonesian words/morphology
            if (idScore >= 1 && idScore >= enScore) return true

            val bubbleLang = detectLanguage(clean, pageDetectedLang)
            if (bubbleLang == "id") return true

            // Page is already verified Indonesian: only translate if THIS bubble is unmistakably long English
            if (pageDetectedLang == "id") {
                val unmistakableForeign = bubbleLang == "en" && enScore >= 3 && idScore == 0 && lettersOnly.length >= 14
                return !unmistakableForeign
            }
        } else {
            val bubbleLang = detectLanguage(clean, pageDetectedLang)
            if (bubbleLang == target) return true
        }

        return false
    }
}
