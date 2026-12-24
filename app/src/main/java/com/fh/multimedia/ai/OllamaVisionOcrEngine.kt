package com.fh.multimedia.ai

import android.graphics.Bitmap
import android.util.Base64
import android.util.Log
import androidx.core.graphics.scale
import com.google.gson.Gson
import com.google.gson.JsonArray
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.ByteArrayOutputStream
import java.util.concurrent.TimeUnit
import kotlin.math.roundToInt

/**
 * Native Ollama Vision OCR & Local Multimodal LLM client adapted from:
 * - github.com/ceodaniyal/local-llm-ocr-ollama
 *
 * Uses native Ollama `/api/chat` endpoint with `images: [base64]` for local vision-capable
 * open-source models such as `qwen2.5vl:3b`, `llava`, `moondream`, and `llama3.2-vision`.
 * Completely free, private, and offline when pointed to localhost/Termux or a LAN Ollama host.
 */
object OllamaVisionOcrEngine {

    private val gson = Gson()
    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    fun normalizeOllamaChatEndpoint(rawUrl: String): String {
        val trimmed = rawUrl.trim().trimEnd('/')
        val base = trimmed.ifBlank { "http://127.0.0.1:11434" }
        return when {
            base.endsWith("/api/chat") || base.endsWith("/api/generate") -> base
            base.endsWith("/v1/chat/completions") -> base.removeSuffix("/v1/chat/completions") + "/api/chat"
            else -> "$base/api/chat"
        }
    }

    fun encodeBitmapToBase64Jpeg(bitmap: Bitmap, maxWidth: Int = 980, quality: Int = 78): String? {
        return runCatching {
            val w = bitmap.width
            val h = bitmap.height
            if (w <= 0 || h <= 0) return null
            val scale = if (w > maxWidth) maxWidth.toFloat() / w.toFloat() else 1f
            val targetW = (w * scale).roundToInt().coerceAtLeast(16)
            val targetH = (h * scale).roundToInt().coerceAtLeast(16)
            val scaled = if (scale < 0.99f) bitmap.scale(targetW, targetH) else bitmap
            val baos = ByteArrayOutputStream()
            scaled.compress(Bitmap.CompressFormat.JPEG, quality, baos)
            if (scaled !== bitmap) scaled.recycle()
            Base64.encodeToString(baos.toByteArray(), Base64.NO_WRAP)
        }.getOrNull()
    }

    fun callOllamaVisionChat(
        okHttpClient: OkHttpClient,
        baseUrl: String,
        model: String,
        prompt: String,
        jpegBase64: String?
    ): String? {
        val endpoint = normalizeOllamaChatEndpoint(baseUrl)
        val chosenModel = model.ifBlank { "qwen2.5vl:3b" }.trim()

        val client = okHttpClient.newBuilder()
            .connectTimeout(4, TimeUnit.SECONDS)
            .readTimeout(28, TimeUnit.SECONDS)
            .callTimeout(32, TimeUnit.SECONDS)
            .build()

        val userMsg = JsonObject().apply {
            addProperty("role", "user")
            addProperty("content", prompt)
            if (!jpegBase64.isNullOrBlank()) {
                add("images", JsonArray().apply { add(jpegBase64) })
            }
        }
        val root = JsonObject().apply {
            addProperty("model", chosenModel)
            addProperty("stream", false)
            add("messages", JsonArray().apply { add(userMsg) })
            add("options", JsonObject().apply {
                addProperty("temperature", 0.25)
            })
        }

        return runCatching {
            val req = Request.Builder()
                .url(endpoint)
                .post(gson.toJson(root).toRequestBody(jsonMediaType))
                .build()
            client.newCall(req).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    Log.w("AIComicOllama", "Ollama HTTP ${resp.code}: ${body.take(140)}")
                    return@use null
                }
                val obj = JsonParser.parseString(body).asJsonObject
                obj.getAsJsonObject("message")?.get("content")?.asString
                    ?: obj.get("response")?.asString
            }
        }.onFailure { err ->
            Log.w("AIComicOllama", "Ollama unavailable at $endpoint: ${err.message}")
        }.getOrNull()
    }

    /**
     * Quick Vision-LLM comic bubble OCR transcription inspired by ceodaniyal/local-llm-ocr-ollama:
     * sends the page image (base64) to local Ollama (`qwen2.5vl:3b` / `llava`) and extracts clean
     * ordered dialogue lines when traditional OCR misses blurry/stylized lettering.
     */
    fun extractComicLinesWithVision(
        okHttpClient: OkHttpClient,
        bitmap: Bitmap,
        baseUrl: String,
        model: String
    ): List<String> {
        val b64 = encodeBitmapToBase64Jpeg(bitmap) ?: return emptyList()
        val prompt = """
            Extract ALL visible comic speech bubbles, narration boxes, and sound text from this comic page in top-to-bottom natural reading order.
            Return ONLY a clean JSON array of strings, preserving exact wording without watermarks or credits:
            ["First bubble text...", "Second bubble text..."]
        """.trimIndent()
        val raw = callOllamaVisionChat(okHttpClient, baseUrl, model, prompt, b64) ?: return emptyList()
        val clean = raw.replace("```json", "").replace("```", "").trim()
        val start = clean.indexOf('[')
        val end = clean.lastIndexOf(']')
        if (start < 0 || end <= start) return emptyList()
        return runCatching {
            val arr = JsonParser.parseString(clean.substring(start, end + 1)).asJsonArray
            arr.mapNotNull { it.takeIf { el -> el.isJsonPrimitive }?.asString?.trim()?.takeIf { s -> s.length >= 2 } }
        }.getOrDefault(emptyList())
    }
}
