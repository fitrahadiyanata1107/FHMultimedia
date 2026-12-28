package com.fh.multimedia.data.sync

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * User-configured Telegram Cloud Backup helper.
 * Requires the user's own Bot Token and Chat ID (no hardcoded credentials).
 */
class TelegramCloudBackupManager(private val client: OkHttpClient) {

    suspend fun uploadBackupJson(
        botToken: String,
        chatId: String,
        backupJson: String
    ): Result<String> = withContext(Dispatchers.IO) {
        val token = botToken.trim()
        val targetChat = chatId.trim()
        if (token.isEmpty() || targetChat.isEmpty()) {
            return@withContext Result.failure(IllegalArgumentException("Bot Token dan Chat ID wajib diisi"))
        }

        val timestamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        val filename = "fh_multimedia_backup_$timestamp.json"
        val fileBody = backupJson.toByteArray(Charsets.UTF_8)
            .toRequestBody("application/json".toMediaType())

        val multipart = MultipartBody.Builder()
            .setType(MultipartBody.FORM)
            .addFormDataPart("chat_id", targetChat)
            .addFormDataPart("caption", "FH Multimedia Backup ($timestamp)")
            .addFormDataPart("document", filename, fileBody)
            .build()

        val req = Request.Builder()
            .url("https://api.telegram.org/bot$token/sendDocument")
            .post(multipart)
            .build()

        runCatching {
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    error("Telegram API HTTP ${resp.code}")
                }
                "Backup berhasil dikirim ke Telegram ($filename)"
            }
        }
    }
}
