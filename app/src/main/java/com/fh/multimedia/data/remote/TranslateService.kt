package com.fh.multimedia.data.remote

import android.util.Log
import com.fh.multimedia.ai.IndonesianHumanizer
import com.fh.multimedia.ai.LanguageDetector
import com.fh.multimedia.ai.TranslationDomain
import com.google.mlkit.common.model.DownloadConditions
import com.google.mlkit.nl.translate.TranslateLanguage
import com.google.mlkit.nl.translate.Translation
import com.google.mlkit.nl.translate.Translator
import com.google.mlkit.nl.translate.TranslatorOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import java.net.URLEncoder
import java.util.concurrent.ConcurrentHashMap

/**
 * Adaptive ML-powered translation engine combining:
 * 1. ML Kit neural Language Identification + Indonesian linguistic scoring (never re-translates already-Indonesian comics/novels).
 * 2. Neural MT (Google GTX + Clients5 mirrors) with detected source-language hint + OCR noise normalization.
 * 3. On-device ML Kit Translation offline/failover fallback.
 * 4. IndonesianHumanizer discourse & grammar refiner so output reads naturally like fluent human dialogue/prose.
 */
class TranslateService(
    private val okHttpClient: OkHttpClient
) {
    private val cache = ConcurrentHashMap<String, String>()
    private val mlTranslatorCache = ConcurrentHashMap<String, Translator>()

    suspend fun translate(
        text: String,
        targetLang: String,
        sourceLangHint: String? = null,
        domain: TranslationDomain = TranslationDomain.COMIC_DIALOGUE
    ): String = withContext(Dispatchers.IO) {
        val clean = text.trim()
        if (clean.isEmpty()) return@withContext ""

        val pageDetected = LanguageDetector.detectLanguage(clean, sourceLangHint)
        if (LanguageDetector.shouldSkipTranslation(clean, targetLang, pageDetected)) {
            return@withContext clean
        }

        val cacheKey = "${domain.name}::$targetLang::$pageDetected::$clean"
        cache[cacheKey]?.let { return@withContext it }

        val normalizedInput = IndonesianHumanizer.normalizeSourceForTranslation(clean).ifBlank { clean }
        val slParam = mapToGoogleSourceLang(pageDetected)

        val mtRaw = resolveBestMultiSourceTranslation(
            normalizedInput = normalizedInput,
            sourceLang = pageDetected,
            slParam = slParam,
            targetLang = targetLang
        ) ?: clean

        val humanized = if (mtRaw == clean) {
            clean
        } else {
            IndonesianHumanizer.humanize(
                rawTranslation = mtRaw,
                sourceOriginal = clean,
                targetLang = targetLang,
                domain = domain
            ).ifBlank { mtRaw }
        }

        cache[cacheKey] = humanized
        humanized
    }

    suspend fun translateBatch(
        texts: List<String>,
        targetLang: String,
        sourceLangHint: String? = null,
        domain: TranslationDomain = TranslationDomain.COMIC_DIALOGUE
    ): Map<String, String> = coroutineScope {
        val unique = texts.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
        if (unique.isEmpty()) return@coroutineScope emptyMap()

        // Page/chapter-level adaptive language check across all lines together
        val pageDetectedLang = LanguageDetector.detectPageLanguage(unique, sourceLangHint)
        val targetShort = targetLang.take(2).lowercase()

        val results = ConcurrentHashMap<String, String>()
        val toTranslate = mutableListOf<String>()

        for (item in unique) {
            if (LanguageDetector.shouldSkipTranslation(item, targetShort, pageDetectedLang)) {
                results[item] = item
            } else {
                val key = "${domain.name}::$targetLang::$pageDetectedLang::$item"
                val hit = cache[key]
                if (hit != null) {
                    results[item] = hit
                } else {
                    toTranslate.add(item)
                }
            }
        }

        if (toTranslate.isEmpty()) {
            return@coroutineScope results
        }

        // Batch contextual translation for better grammar & pronoun coherence when multiple bubbles exist
        toTranslate.chunked(6).forEach { chunk ->
            chunk.map { item ->
                async {
                    val key = "${domain.name}::$targetLang::$pageDetectedLang::$item"
                    val normalizedInput = IndonesianHumanizer.normalizeSourceForTranslation(item).ifBlank { item }
                    val itemLang = if (LanguageDetector.hasForeignNonLatinScript(item)) {
                        LanguageDetector.detectScriptLanguage(item) ?: pageDetectedLang
                    } else {
                        pageDetectedLang
                    }
                    val slParam = mapToGoogleSourceLang(itemLang)
                    val mtRaw = resolveBestMultiSourceTranslation(
                        normalizedInput = normalizedInput,
                        sourceLang = itemLang,
                        slParam = slParam,
                        targetLang = targetLang
                    ) ?: item

                    val finalOut = if (mtRaw == item) {
                        item
                    } else {
                        IndonesianHumanizer.humanize(
                            rawTranslation = mtRaw,
                            sourceOriginal = item,
                            targetLang = targetLang,
                            domain = domain
                        ).ifBlank { mtRaw }
                    }
                    cache[key] = finalOut
                    results[item] = finalOut
                }
            }.awaitAll()
        }
        results
    }

    private suspend fun resolveBestMultiSourceTranslation(
        normalizedInput: String,
        sourceLang: String?,
        slParam: String,
        targetLang: String
    ): String? {
        val gtx = fetchGoogleGtx(normalizedInput, slParam, targetLang)
        if (gtx != null && !looksUntranslatedEcho(normalizedInput, gtx, sourceLang, targetLang)) {
            return gtx
        }
        val client5 = fetchGoogleClient5(normalizedInput, slParam, targetLang)
        if (client5 != null && !looksUntranslatedEcho(normalizedInput, client5, sourceLang, targetLang)) {
            return client5
        }
        val lingva = fetchLingvaTranslate(normalizedInput, slParam, targetLang)
        if (lingva != null && !looksUntranslatedEcho(normalizedInput, lingva, sourceLang, targetLang)) {
            return lingva
        }
        val myMemory = fetchMyMemoryTranslate(normalizedInput, sourceLang ?: slParam, targetLang)
        if (myMemory != null && !looksUntranslatedEcho(normalizedInput, myMemory, sourceLang, targetLang)) {
            return myMemory
        }
        val mlKit = translateWithMlKitFallback(normalizedInput, sourceLang, targetLang)
        return mlKit ?: gtx ?: client5 ?: lingva ?: myMemory
    }

    private fun looksUntranslatedEcho(
        source: String,
        candidate: String,
        sourceLang: String?,
        targetLang: String
    ): Boolean {
        val tShort = targetLang.take(2).lowercase()
        val sShort = sourceLang?.take(2)?.lowercase()
        if (tShort == sShort) return false
        val a = source.lowercase().replace(Regex("[^a-z0-9 ]"), "").trim()
        val b = candidate.lowercase().replace(Regex("[^a-z0-9 ]"), "").trim()
        if (a.length < 6 || b.isEmpty()) return false
        return a == b
    }

    private fun fetchLingvaTranslate(text: String, sourceLang: String, targetLang: String): String? {
        val sl = if (sourceLang.isBlank()) "auto" else sourceLang.take(2).lowercase()
        val tl = targetLang.take(2).lowercase()
        val encoded = URLEncoder.encode(text, "UTF-8").replace("+", "%20")
        val hosts = listOf("https://lingva.ml", "https://lingva.thedaviddelta.com")
        for (host in hosts) {
            val out = runCatching {
                val url = "$host/api/v1/$sl/$tl/$encoded"
                val request = Request.Builder()
                    .url(url)
                    .header("User-Agent", "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36")
                    .build()
                okHttpClient.newCall(request).execute().use { resp ->
                    if (!resp.isSuccessful) return@use null
                    val body = resp.body?.string() ?: return@use null
                    org.json.JSONObject(body).optString("translation").trim().takeIf { it.isNotEmpty() }
                }
            }.getOrNull()
            if (out != null) return out
        }
        return null
    }

    private fun fetchMyMemoryTranslate(text: String, sourceLang: String, targetLang: String): String? {
        val sl = when (sourceLang.take(2).lowercase()) {
            "auto", "" -> "en"
            else -> sourceLang.take(2).lowercase()
        }
        val tl = targetLang.take(2).lowercase()
        if (sl == tl || text.length > 480) return null
        return runCatching {
            val encoded = URLEncoder.encode(text, "UTF-8")
            val url = "https://api.mymemory.translated.net/get?q=$encoded&langpair=$sl|$tl"
            val request = Request.Builder()
                .url(url)
                .header("User-Agent", "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36")
                .build()
            okHttpClient.newCall(request).execute().use { resp ->
                if (!resp.isSuccessful) return@use null
                val body = resp.body?.string() ?: return@use null
                val root = org.json.JSONObject(body)
                val data = root.optJSONObject("responseData") ?: return@use null
                val translated = data.optString("translatedText").trim()
                val status = root.optInt("responseStatus", 200)
                if (status == 200 && translated.isNotEmpty() && !translated.contains("MYMEMORY WARNING", ignoreCase = true)) {
                    translated
                } else {
                    null
                }
            }
        }.getOrNull()
    }

    private fun mapToGoogleSourceLang(detected: String?): String {
        return when (detected?.lowercase()?.take(2)) {
            "ja", "ko", "zh", "en", "fr", "es", "de", "ms", "id", "th", "vi", "ru", "ar" -> detected.lowercase().take(2)
            else -> "auto"
        }
    }

    private fun fetchGoogleGtx(text: String, sourceLang: String, targetLang: String): String? {
        return runCatching {
            val encoded = URLEncoder.encode(text, "UTF-8")
            val url = "https://translate.google.com/translate_a/single?client=gtx&sl=$sourceLang&tl=$targetLang&dt=t&q=$encoded"
            val request = Request.Builder()
                .url(url)
                .header("User-Agent", "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36")
                .build()

            okHttpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return@runCatching null
                val body = response.body?.string() ?: return@runCatching null
                val root = JSONArray(body)
                val sentences = root.optJSONArray(0) ?: return@runCatching null
                val sb = StringBuilder()
                for (i in 0 until sentences.length()) {
                    val item = sentences.optJSONArray(i)
                    sb.append(item?.optString(0).orEmpty())
                }
                sb.toString().trim().takeIf { it.isNotEmpty() }
            }
        }.getOrNull()
    }

    private fun fetchGoogleClient5(text: String, sourceLang: String, targetLang: String): String? {
        return runCatching {
            val encoded = URLEncoder.encode(text, "UTF-8")
            val url = "https://clients5.google.com/translate_a/t?client=dict-chrome-ex&sl=$sourceLang&tl=$targetLang&q=$encoded"
            val request = Request.Builder()
                .url(url)
                .header("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36")
                .build()
            okHttpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return@runCatching null
                val body = response.body?.string()?.trim() ?: return@runCatching null
                val arr = JSONArray(body)
                if (arr.length() == 0) return@runCatching null
                val first = arr.opt(0)
                when (first) {
                    is String -> first.trim().takeIf { it.isNotEmpty() }
                    is JSONArray -> first.optString(0).trim().takeIf { it.isNotEmpty() }
                    else -> null
                }
            }
        }.getOrNull()
    }

    private suspend fun translateWithMlKitFallback(
        text: String,
        detectedSourceLang: String?,
        targetLang: String
    ): String? {
        val mlSource = when (detectedSourceLang?.lowercase()?.take(2)) {
            "ja" -> TranslateLanguage.JAPANESE
            "ko" -> TranslateLanguage.KOREAN
            "zh" -> TranslateLanguage.CHINESE
            "fr" -> TranslateLanguage.FRENCH
            "es" -> TranslateLanguage.SPANISH
            "de" -> TranslateLanguage.GERMAN
            "ms" -> TranslateLanguage.MALAY
            else -> TranslateLanguage.ENGLISH
        }
        val mlTarget = when (targetLang.lowercase().take(2)) {
            "id" -> TranslateLanguage.INDONESIAN
            "en" -> TranslateLanguage.ENGLISH
            "ms" -> TranslateLanguage.MALAY
            "ja" -> TranslateLanguage.JAPANESE
            "ko" -> TranslateLanguage.KOREAN
            "zh" -> TranslateLanguage.CHINESE
            else -> return null
        }
        if (mlSource == mlTarget) return text

        return runCatching {
            val key = "${mlSource}_$mlTarget"
            val translator = mlTranslatorCache.getOrPut(key) {
                Translation.getClient(
                    TranslatorOptions.Builder()
                        .setSourceLanguage(mlSource)
                        .setTargetLanguage(mlTarget)
                        .build()
                )
            }
            withTimeoutOrNull(8000L) {
                val conditions = DownloadConditions.Builder().build()
                translator.downloadModelIfNeeded(conditions).await()
                translator.translate(text).await().trim().takeIf { it.isNotEmpty() }
            }
        }.onFailure {
            Log.w("AIComicTranslate", "ML Kit fallback skipped: ${it.message}")
        }.getOrNull()
    }
}
