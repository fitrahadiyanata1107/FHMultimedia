package com.fh.multimedia.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage

data class ScheduleCardItem(
    val id: String,
    val title: String,
    val badge: String = "",
    val subtitle: String = "",
    val posterUrl: String = "",
    val onClick: () -> Unit = {}
)

/**
 * Lilevy-style weekly release schedule chip strip (`Sen`..`Min`) with red `#E50914` active accent.
 * - Filters strictly to ongoing items (excludes completed/tamat).
 * - Shows a popup dialog with ALL matching items when a day chip is tapped (hidden by default).
 */
@Composable
fun WeeklyScheduleBar(
    modifier: Modifier = Modifier,
    title: String = "Jadwal Update Mingguan",
    items: List<ScheduleCardItem> = emptyList(),
    onDaySelected: (Int) -> Unit = {}
) {
    val days = listOf("Sen", "Sel", "Rab", "Kam", "Jum", "Sab", "Min")
    val fullDayNames = listOf("Senin", "Selasa", "Rabu", "Kamis", "Jumat", "Sabtu", "Minggu")
    var popupDayIndex by remember { mutableStateOf<Int?>(null) }
    var liveScheduleByDay by remember { mutableStateOf<Map<String, List<ScheduleCardItem>>>(emptyMap()) }
    var liveLoading by remember { mutableStateOf(false) }
    val accentRed = Color(0xFFE50914)
    val context = LocalContext.current

    LaunchedEffect(Unit) {
        if (SankavollereiScheduleCache.byDay.isNotEmpty()) {
            liveScheduleByDay = SankavollereiScheduleCache.byDay
            return@LaunchedEffect
        }
        liveLoading = true
        val fetched = withContext(Dispatchers.IO) {
            fetchSankavollereiSchedule(context)
        }
        if (fetched.isNotEmpty()) {
            SankavollereiScheduleCache.byDay = fetched
            liveScheduleByDay = fetched
        }
        liveLoading = false
    }

    val ongoingItems = remember(items) {
        items.filter { entry ->
            val b = entry.badge.lowercase()
            !b.contains("complete") && !b.contains("tamat") && !b.contains("end")
        }
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
    ) {
        Text(
            text = title,
            color = Color.White,
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold
        )
        Spacer(Modifier.height(8.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            days.forEachIndexed { idx, label ->
                val isSelected = popupDayIndex == idx
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (isSelected) accentRed else Color(0xFF1C1C24))
                        .clickable {
                            popupDayIndex = idx
                            onDaySelected(idx)
                        }
                        .padding(horizontal = 14.dp, vertical = 7.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = label,
                        color = if (isSelected) Color.White else Color(0xFFB0B3C1),
                        fontSize = 12.sp,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                    )
                }
            }
        }
    }

    popupDayIndex?.let { dayIdx ->
        val dayName = fullDayNames[dayIdx]
        val liveForDay = liveScheduleByDay[dayName].orEmpty()
        val dayItems = remember(liveForDay, ongoingItems, dayIdx) {
            if (liveForDay.isNotEmpty()) liveForDay
            else ongoingItems.filterIndexed { index, _ -> index % 7 == dayIdx }
        }
        Dialog(
            onDismissRequest = { popupDayIndex = null },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Surface(
                color = Color(0xFF101016),
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier
                    .fillMaxWidth(0.94f)
                    .fillMaxHeight(0.82f)
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "$title — ${fullDayNames[dayIdx]}",
                                color = Color.White,
                                fontWeight = FontWeight.Bold,
                                fontSize = 15.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = if (liveLoading && liveForDay.isEmpty()) "Memuat jadwal real-time Sankavollerei..."
                                       else "${dayItems.size} judul ongoing" + if (liveForDay.isNotEmpty()) " • Sankavollerei Live" else "",
                                color = Color(0xFF9CA3AF),
                                fontSize = 11.sp
                            )
                        }
                        IconButton(onClick = { popupDayIndex = null }) {
                            Icon(Icons.Default.Close, contentDescription = "Tutup", tint = Color.White)
                        }
                    }
                    if (dayItems.isEmpty()) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f),
                            contentAlignment = Alignment.Center
                        ) {
                            Text("Belum ada jadwal ongoing untuk hari ini.", color = Color(0xFF9CA3AF), fontSize = 13.sp)
                        }
                    } else {
                        LazyColumn(
                            modifier = Modifier.weight(1f),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            items(dayItems, key = { it.id }) { entry ->
                                Card(
                                    colors = CardDefaults.cardColors(containerColor = Color(0xFF16161C)),
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            popupDayIndex = null
                                            entry.onClick()
                                        }
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(8.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        AsyncImage(
                                            model = entry.posterUrl,
                                            contentDescription = entry.title,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier
                                                .size(width = 48.dp, height = 66.dp)
                                                .clip(RoundedCornerShape(8.dp))
                                                .background(Color(0xFF23232D))
                                        )
                                        Spacer(Modifier.width(10.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            if (entry.badge.isNotBlank()) {
                                                Text(
                                                    text = entry.badge,
                                                    color = Color(0xFF22C55E),
                                                    fontSize = 10.sp,
                                                    fontWeight = FontWeight.SemiBold,
                                                    maxLines = 1
                                                )
                                            }
                                            Text(
                                                text = entry.title,
                                                color = Color.White,
                                                fontSize = 13.sp,
                                                fontWeight = FontWeight.Bold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            if (entry.subtitle.isNotBlank()) {
                                                Text(
                                                    text = entry.subtitle,
                                                    color = Color(0xFF9CA3AF),
                                                    fontSize = 11.sp,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

private object SankavollereiScheduleCache {
    @Volatile
    var byDay: Map<String, List<ScheduleCardItem>> = emptyMap()
}

private fun fetchSankavollereiSchedule(context: android.content.Context): Map<String, List<ScheduleCardItem>> {
    return runCatching {
        val client = (context.applicationContext as? com.fh.multimedia.FhMultimediaApp)?.okHttpClient
            ?: OkHttpClient()
        val req = Request.Builder()
            .url("https://www.sankavollerei.web.id/anime/schedule")
            .header("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 Chrome/131.0.0.0 Safari/537.36")
            .header("Referer", "https://www.sankavollerei.web.id/")
            .get()
            .build()
        client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return emptyMap()
            val body = resp.body?.string().orEmpty()
            val root = JSONObject(body)
            val dataArr = root.optJSONArray("data") ?: return emptyMap()
            val result = mutableMapOf<String, List<ScheduleCardItem>>()
            for (i in 0 until dataArr.length()) {
                val dayObj = dataArr.optJSONObject(i) ?: continue
                val dayName = dayObj.optString("day").trim()
                val animeArr = dayObj.optJSONArray("anime_list") ?: continue
                val list = mutableListOf<ScheduleCardItem>()
                for (j in 0 until animeArr.length()) {
                    val item = animeArr.optJSONObject(j) ?: continue
                    val title = item.optString("title").trim()
                    val slug = item.optString("slug").trim()
                    val poster = item.optString("poster").trim()
                    if (title.isNotEmpty()) {
                        list.add(
                            ScheduleCardItem(
                                id = "sanka_${dayName}_${slug.ifEmpty { j.toString() }}",
                                title = title,
                                badge = "Ongoing • $dayName",
                                subtitle = "Sankavollerei Live Schedule",
                                posterUrl = poster
                            )
                        )
                    }
                }
                if (dayName.isNotEmpty() && list.isNotEmpty()) {
                    result[dayName] = list
                }
            }
            result
        }
    }.getOrDefault(emptyMap())
}
