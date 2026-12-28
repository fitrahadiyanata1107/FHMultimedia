package com.fh.multimedia.ui.components

import android.content.Context
import android.os.Environment
import android.os.StatFs
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.util.Locale

private object OfflinePrefsStore {
    private const val PREF = "fh_offline_prefs"
    private const val KEY_WIFI_ONLY = "wifi_only"
    private const val KEY_AUTO_DELETE = "auto_delete_after_read"

    fun isWifiOnly(context: Context): Boolean =
        context.getSharedPreferences(PREF, Context.MODE_PRIVATE).getBoolean(KEY_WIFI_ONLY, true)

    fun setWifiOnly(context: Context, value: Boolean) {
        context.getSharedPreferences(PREF, Context.MODE_PRIVATE).edit().putBoolean(KEY_WIFI_ONLY, value).apply()
    }

    fun isAutoDelete(context: Context): Boolean =
        context.getSharedPreferences(PREF, Context.MODE_PRIVATE).getBoolean(KEY_AUTO_DELETE, false)

    fun setAutoDelete(context: Context, value: Boolean) {
        context.getSharedPreferences(PREF, Context.MODE_PRIVATE).edit().putBoolean(KEY_AUTO_DELETE, value).apply()
    }
}

/**
 * Lilevy-style Offline Storage card showing live device free/total storage via StatFs,
 * plus persistent Wi-Fi-only and auto-delete-after-read toggles.
 */
@Composable
fun OfflineStorageCard(
    modifier: Modifier = Modifier,
    usedByAppBytes: Long = 0L
) {
    val context = LocalContext.current
    var wifiOnly by remember { mutableStateOf(OfflinePrefsStore.isWifiOnly(context)) }
    var autoDelete by remember { mutableStateOf(OfflinePrefsStore.isAutoDelete(context)) }

    val (freeGb, totalGb, usedFraction) = remember {
        runCatching {
            val stat = StatFs(Environment.getDataDirectory().path)
            val total = stat.blockCountLong * stat.blockSizeLong
            val free = stat.availableBlocksLong * stat.blockSizeLong
            val used = (total - free).coerceAtLeast(0L)
            Triple(
                free / (1024.0 * 1024.0 * 1024.0),
                total / (1024.0 * 1024.0 * 1024.0),
                if (total > 0) (used.toFloat() / total.toFloat()).coerceIn(0f, 1f) else 0f
            )
        }.getOrDefault(Triple(0.0, 0.0, 0f))
    }

    val accentRed = Color(0xFFE50914)
    val usedText = if (usedByAppBytes <= 0L) "0 B" else String.format(Locale.US, "%.1f MB", usedByAppBytes / (1024.0 * 1024.0))

    Card(
        colors = CardDefaults.cardColors(containerColor = Color(0xFF16161C)),
        shape = RoundedCornerShape(16.dp),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.fillMaxWidth().padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Penyimpanan Offline", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                    Text(
                        text = String.format(Locale.US, "Ruang bebas %.2f GB dari %.2f GB", freeGb, totalGb),
                        color = Color(0xFF9CA3AF),
                        fontSize = 11.sp
                    )
                }
                Text(usedText, color = Color(0xFF22C55E), fontWeight = FontWeight.Bold, fontSize = 15.sp)
            }
            Spacer(Modifier.height(10.dp))
            LinearProgressIndicator(
                progress = { usedFraction },
                color = Color(0xFFF59E0B),
                trackColor = Color(0xFF2C2C36),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(RoundedCornerShape(4.dp))
            )
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Box(modifier = Modifier.size(8.dp).clip(CircleShape).background(Color(0xFF22C55E)))
                    Text("App $usedText", color = Color(0xFF9CA3AF), fontSize = 10.sp)
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Box(modifier = Modifier.size(8.dp).clip(CircleShape).background(Color(0xFFF59E0B)))
                    Text("Batas aman 150 MB", color = Color(0xFF9CA3AF), fontSize = 10.sp)
                }
            }
            Spacer(Modifier.height(12.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Hanya unduh lewat Wi-Fi", color = Color.White, fontSize = 13.sp)
                Switch(
                    checked = wifiOnly,
                    onCheckedChange = {
                        wifiOnly = it
                        OfflinePrefsStore.setWifiOnly(context, it)
                    },
                    colors = SwitchDefaults.colors(checkedTrackColor = accentRed)
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Hapus otomatis setelah selesai dibaca", color = Color.White, fontSize = 13.sp)
                Switch(
                    checked = autoDelete,
                    onCheckedChange = {
                        autoDelete = it
                        OfflinePrefsStore.setAutoDelete(context, it)
                    },
                    colors = SwitchDefaults.colors(checkedTrackColor = accentRed)
                )
            }
        }
    }
}
