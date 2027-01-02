package com.fh.multimedia.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.LiveTv
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.MediaItem
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import coil.compose.AsyncImage
import com.fh.multimedia.FhMultimediaApp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Request

data class IptvChannel(
    val name: String,
    val logoUrl: String,
    val group: String,
    val streamUrl: String
)

/**
 * Built-in IPTV live streaming tab powered by Media3 ExoPlayer and public `iptv-org` M3U playlists.
 */
@Composable
fun IptvScreen(
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val view = LocalView.current
    val app = remember(context) { context.applicationContext as? FhMultimediaApp }
    val client = remember(app) { app?.okHttpClient ?: okhttp3.OkHttpClient() }

    val remoteIptv by (app?.remoteSourceRegistry?.iptvPlaylists?.collectAsStateWithLifecycle()
        ?: remember { mutableStateOf(emptyList()) })
    val defaultPlaylists = remember {
        listOf(
            "Indonesia" to "https://iptv-org.github.io/iptv/countries/id.m3u",
            "News" to "https://iptv-org.github.io/iptv/categories/news.m3u",
            "Movies" to "https://iptv-org.github.io/iptv/categories/movies.m3u",
            "Music" to "https://iptv-org.github.io/iptv/categories/music.m3u"
        )
    }
    val playlists = remember(remoteIptv) {
        if (remoteIptv.isNotEmpty()) remoteIptv else defaultPlaylists
    }

    var selectedPlaylistIdx by remember { mutableStateOf(0) }
    var channels by remember { mutableStateOf<List<IptvChannel>>(emptyList()) }
    var search by remember { mutableStateOf("") }
    var isLoading by remember { mutableStateOf(true) }
    var activeChannel by remember { mutableStateOf<IptvChannel?>(null) }

    val exoPlayer = remember { ExoPlayer.Builder(context).build() }

    DisposableEffect(exoPlayer, view) {
        view.keepScreenOn = true
        onDispose {
            view.keepScreenOn = false
            exoPlayer.release()
        }
    }

    LaunchedEffect(selectedPlaylistIdx) {
        isLoading = true
        val url = playlists[selectedPlaylistIdx].second
        channels = withContext(Dispatchers.IO) {
            runCatching {
                val req = Request.Builder().url(url).build()
                val raw = client.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) "" else resp.body?.string().orEmpty()
                }
                parseM3uPlaylist(raw)
            }.getOrDefault(emptyList())
        }
        isLoading = false
    }

    val filtered = remember(channels, search) {
        val q = search.trim()
        if (q.isBlank()) channels else channels.filter { it.name.contains(q, ignoreCase = true) || it.group.contains(q, ignoreCase = true) }
    }

    Column(modifier = modifier.fillMaxSize()) {
        if (activeChannel != null) {
            AndroidView(
                factory = { ctx ->
                    PlayerView(ctx).apply {
                        player = exoPlayer
                        useController = true
                    }
                },
                update = { pv -> if (pv.player !== exoPlayer) pv.player = exoPlayer },
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(16f / 9f)
                    .background(Color.Black)
            )
            Text(
                text = "Live: ${activeChannel!!.name}",
                fontWeight = FontWeight.Bold,
                fontSize = 13.sp,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
            )
        }

        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 6.dp)
        ) {
            playlists.forEachIndexed { idx, (label, _) ->
                FilterChip(
                    selected = selectedPlaylistIdx == idx,
                    onClick = { selectedPlaylistIdx = idx },
                    label = { Text(label, fontSize = 12.sp) }
                )
            }
        }

        OutlinedTextField(
            value = search,
            onValueChange = { search = it },
            placeholder = { Text("Cari channel IPTV...", fontSize = 13.sp) },
            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
            singleLine = true,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 4.dp)
        )

        Spacer(Modifier.height(4.dp))

        if (isLoading) {
            Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
        } else {
            LazyColumn(
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(filtered, key = { "${it.name}|${it.streamUrl}" }) { ch ->
                    val isCurrent = activeChannel?.streamUrl == ch.streamUrl
                    Card(
                        colors = CardDefaults.cardColors(
                            containerColor = if (isCurrent) {
                                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f)
                            } else {
                                MaterialTheme.colorScheme.surfaceContainerLow
                            }
                        ),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                activeChannel = ch
                                exoPlayer.setMediaItem(MediaItem.fromUri(ch.streamUrl))
                                exoPlayer.prepare()
                                exoPlayer.play()
                            }
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(10.dp)
                        ) {
                            if (ch.logoUrl.isNotBlank()) {
                                AsyncImage(
                                    model = ch.logoUrl,
                                    contentDescription = ch.name,
                                    contentScale = ContentScale.Fit,
                                    modifier = Modifier
                                        .size(40.dp)
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(Color.Black.copy(alpha = 0.1f))
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Default.LiveTv,
                                    contentDescription = null,
                                    modifier = Modifier.size(36.dp)
                                )
                            }
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(ch.name, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                if (ch.group.isNotBlank()) {
                                    Text(ch.group, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun parseM3uPlaylist(raw: String): List<IptvChannel> {
    if (raw.isBlank()) return emptyList()
    val lines = raw.lineSequence().map { it.trim() }.toList()
    val out = mutableListOf<IptvChannel>()
    var pendingName = ""
    var pendingLogo = ""
    var pendingGroup = ""
    for (line in lines) {
        if (line.startsWith("#EXTINF")) {
            pendingName = line.substringAfterLast(",", "").trim()
            pendingLogo = Regex("""tvg-logo="([^"]*)"""").find(line)?.groupValues?.getOrNull(1).orEmpty()
            pendingGroup = Regex("""group-title="([^"]*)"""").find(line)?.groupValues?.getOrNull(1).orEmpty()
        } else if (line.startsWith("http://") || line.startsWith("https://")) {
            if (pendingName.isNotBlank()) {
                out.add(IptvChannel(pendingName, pendingLogo, pendingGroup, line))
            }
            pendingName = ""
            pendingLogo = ""
            pendingGroup = ""
        }
    }
    return out.take(120)
}
