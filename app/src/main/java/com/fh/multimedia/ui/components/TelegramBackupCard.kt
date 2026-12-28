package com.fh.multimedia.ui.components

import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fh.multimedia.FhMultimediaApp
import com.fh.multimedia.data.sync.TelegramCloudBackupManager
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient

/**
 * Collapsible Telegram Cloud Backup card.
 * Bot Token and Chat ID are stored ONLY in local device SharedPreferences.
 */
@Composable
fun TelegramBackupCard(
    modifier: Modifier = Modifier,
    backupJsonProvider: () -> String = { "{}" }
) {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("fh_telegram_backup", Context.MODE_PRIVATE) }
    var expanded by remember { mutableStateOf(false) }
    var botToken by remember { mutableStateOf(prefs.getString("bot_token", "") ?: "") }
    var chatId by remember { mutableStateOf(prefs.getString("chat_id", "") ?: "") }
    var sending by remember { mutableStateOf(false) }
    var statusText by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()

    Card(
        colors = CardDefaults.cardColors(containerColor = Color(0xFF16161C)),
        shape = RoundedCornerShape(14.dp),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { expanded = !expanded },
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Telegram Cloud Backup",
                        color = Color.White,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = if (botToken.isNotBlank() && chatId.isNotBlank()) "Terkonfigurasi (lokal HP)"
                               else "Ketuk untuk atur Bot Token & Chat ID",
                        color = Color(0xFF9CA3AF),
                        fontSize = 11.sp
                    )
                }
                Text(
                    text = if (expanded) "Tutup" else "Atur",
                    color = Color(0xFFE50914),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }

            if (expanded) {
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = botToken,
                    onValueChange = {
                        botToken = it
                        prefs.edit().putString("bot_token", it.trim()).apply()
                    },
                    label = { Text("Bot Token (lokal)", fontSize = 12.sp) },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = chatId,
                    onValueChange = {
                        chatId = it
                        prefs.edit().putString("chat_id", it.trim()).apply()
                    },
                    label = { Text("Chat ID Telegram", fontSize = 12.sp) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(10.dp))
                Button(
                    onClick = {
                        sending = true
                        statusText = null
                        scope.launch {
                            val client = (context.applicationContext as? FhMultimediaApp)?.okHttpClient
                                ?: OkHttpClient()
                            val res = TelegramCloudBackupManager(client)
                                .uploadBackupJson(botToken, chatId, backupJsonProvider())
                            sending = false
                            res.onSuccess { msg ->
                                statusText = msg
                                Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                            }.onFailure { err ->
                                statusText = "Gagal: ${err.message}"
                            }
                        }
                    },
                    enabled = !sending && botToken.isNotBlank() && chatId.isNotBlank(),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFE50914)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(if (sending) "Mengirim..." else "Kirim Backup ke Telegram", color = Color.White)
                }
                statusText?.let {
                    Spacer(Modifier.height(6.dp))
                    Text(it, color = Color(0xFFD1D5DB), fontSize = 11.sp)
                }
            }
        }
    }
}
