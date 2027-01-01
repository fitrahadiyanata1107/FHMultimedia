package com.fh.multimedia.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fh.multimedia.BuildConfig
import com.fh.multimedia.data.update.GitHubOtaUpdater
import com.fh.multimedia.data.update.OtaUpdateState
import com.fh.multimedia.ui.theme.EmeraldSafe
import kotlinx.coroutines.launch

/**
 * Settings card for checking, downloading, and installing OTA APK updates from GitHub Releases.
 */
@Composable
fun AppUpdateCard(
    modifier: Modifier = Modifier,
    updater: GitHubOtaUpdater
) {
    val state by updater.state.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    var expanded by remember { mutableStateOf(false) }

    ExpandableSectionCard(
        modifier = modifier,
        title = "Update Aplikasi (OTA GitHub)",
        subtitle = "Versi terpasang: v${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})",
        expanded = expanded,
        onToggleExpand = { expanded = !expanded }
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            when (val current = state) {
                is OtaUpdateState.Idle -> {
                    Text(
                        text = "Terhubung langsung ke GitHub Releases (${GitHubOtaUpdater.REPO_OWNER}/${GitHubOtaUpdater.REPO_NAME}).",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedButton(
                        onClick = { scope.launch { updater.checkForUpdates() } },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Cek Update Sekarang")
                    }
                }
                is OtaUpdateState.Checking -> {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Memeriksa release terbaru di GitHub...", fontSize = 12.sp)
                    }
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                }
                is OtaUpdateState.UpToDate -> {
                    Text(
                        text = "Aplikasi sudah versi terbaru (v${current.currentVersion}).",
                        fontSize = 12.sp,
                        color = EmeraldSafe,
                        fontWeight = FontWeight.Medium
                    )
                    OutlinedButton(
                        onClick = { scope.launch { updater.checkForUpdates() } },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Cek Ulang")
                    }
                }
                is OtaUpdateState.UpdateAvailable -> {
                    val rel = current.release
                    val sizeMb = if (rel.apkSizeBytes > 0L) {
                        " • %.1f MB".format(rel.apkSizeBytes / (1024f * 1024f))
                    } else ""
                    Text(
                        text = "Update tersedia: ${rel.tagName}$sizeMb",
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.primary
                    )
                    if (rel.releaseNotes.isNotBlank()) {
                        Text(
                            text = rel.releaseNotes.take(400),
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Button(
                        onClick = { scope.launch { updater.downloadAndPrepareInstall(rel) } },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Default.CloudDownload, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Unduh & Pasang Update")
                    }
                }
                is OtaUpdateState.Downloading -> {
                    val pct = (current.progress * 100).toInt()
                    Text(
                        text = "Mengunduh ${current.release.apkFileName}... $pct%",
                        fontSize = 12.sp
                    )
                    Spacer(Modifier.height(2.dp))
                    LinearProgressIndicator(
                        progress = { current.progress },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                is OtaUpdateState.ReadyToInstall -> {
                    Text(
                        text = "File APK siap dipasang (${current.release.tagName}).",
                        fontSize = 12.sp,
                        color = EmeraldSafe,
                        fontWeight = FontWeight.Medium
                    )
                    Button(
                        onClick = { updater.launchInstaller(current.apkFile) },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Default.SystemUpdate, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Pasang Sekarang")
                    }
                }
                is OtaUpdateState.Error -> {
                    Text(
                        text = current.message,
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.error
                    )
                    OutlinedButton(
                        onClick = { scope.launch { updater.checkForUpdates() } },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Coba Lagi")
                    }
                }
            }
        }
    }
}
