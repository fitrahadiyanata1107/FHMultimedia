package com.fh.multimedia.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Analytics
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.fh.multimedia.ai.CharacterMemoryHub
import com.fh.multimedia.ai.LocalHermesAiEngine
import com.fh.multimedia.ui.theme.GoldBright
import com.fh.multimedia.ui.theme.VioletPrimary
import kotlinx.coroutines.launch
import java.util.Locale

@Composable
fun LocalAiStudioDialog(
    hermesEngine: LocalHermesAiEngine,
    comicSourcesCount: Int,
    novelSourcesCount: Int,
    videoSourcesCount: Int,
    comicCountLoaded: Int,
    novelCountLoaded: Int,
    videoCountLoaded: Int,
    historyCount: Int,
    bookmarksCount: Int,
    activeSeriesTitle: String,
    isHermesEnabled: Boolean = true,
    onToggleHermesEnabled: (Boolean) -> Unit = {},
    isAutonomousEnabled: Boolean = false,
    onToggleAutonomousMode: (Boolean) -> Unit = {},
    onSelectModelId: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val engineState by hermesEngine.state.collectAsStateWithLifecycle()
    val hermesActive = isHermesEnabled && engineState.isHermesEnabled
    val castRevision by CharacterMemoryHub.castUpdateCounter.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    var selectedTab by remember { mutableIntStateOf(0) }
    var agentQuery by remember { mutableStateOf("Analisa aplikasi, karakter komik, dan optimalkan storytelling Auto Read") }
    var showThinkTrace by remember { mutableStateOf(false) }

    val castNodes = remember(activeSeriesTitle, engineState.latestReport, castRevision) {
        CharacterMemoryHub.getAllCastSummary(
            preferredSeriesKey = activeSeriesTitle.trim().lowercase().ifBlank { "comic" },
            maxCast = 24
        )
    }

    LaunchedEffect(Unit) {
        hermesEngine.refreshHardwareSnapshot()
        if (hermesActive && engineState.latestReport == null) {
            hermesEngine.runAppAnalysisAgent(
                userQuery = agentQuery,
                comicSourcesCount = comicSourcesCount,
                novelSourcesCount = novelSourcesCount,
                videoSourcesCount = videoSourcesCount,
                comicCountLoaded = comicCountLoaded,
                novelCountLoaded = novelCountLoaded,
                videoCountLoaded = videoCountLoaded,
                historyCount = historyCount,
                bookmarksCount = bookmarksCount,
                activeSeriesTitle = activeSeriesTitle
            )
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .imePadding(),
            color = MaterialTheme.colorScheme.background
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                // Header
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            Brush.horizontalGradient(
                                listOf(Color(0xFF150E36), Color(0xFF0A1B2E))
                            )
                        )
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Default.Psychology,
                        contentDescription = null,
                        tint = Color(0xFF22D3EE),
                        modifier = Modifier.size(24.dp)
                    )
                    Spacer(Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Hermes AI Lokal & Storytelling",
                            color = Color.White,
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 15.sp
                        )
                        Text(
                            text = engineState.loadStatusMessage,
                            color = Color(0xFF94A3B8),
                            fontSize = 11.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    androidx.compose.material3.Switch(
                        checked = hermesActive,
                        onCheckedChange = { enabled ->
                            onToggleHermesEnabled(enabled)
                            hermesEngine.setHermesEnabled(enabled)
                            if (!enabled) onToggleAutonomousMode(false)
                        }
                    )
                    IconButton(onClick = { hermesEngine.refreshHardwareSnapshot() }) {
                        Icon(Icons.Default.Refresh, contentDescription = "Refresh HW", tint = GoldBright)
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Default.Close, contentDescription = "Tutup", tint = Color.White)
                    }
                }
                if (!hermesActive) {
                    Surface(
                        color = Color(0xFF3F1D2E),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "Hermes AI & WebGPU dimatikan (Memori dibebaskan • Aplikasi lebih ringan)",
                                color = Color(0xFFFDE68A),
                                fontSize = 11.sp,
                                modifier = Modifier.weight(1f)
                            )
                            androidx.compose.material3.TextButton(
                                onClick = {
                                    onToggleHermesEnabled(true)
                                    hermesEngine.setHermesEnabled(true)
                                }
                            ) {
                                Text("Aktifkan", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color(0xFF34D399))
                            }
                        }
                    }
                }

                // Real-time Hardware Bar (adapted from Hermes Studio Hardware Usage Bar)
                val hw = engineState.hardware
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = 14.dp, vertical = 7.dp),
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        HwStatBadge(
                            icon = Icons.Default.Memory,
                            label = "RAM ${hw.usedRamGb}/${hw.totalRamGb} GB (${hw.ramPercent}%)",
                            tint = Color(0xFF22D3EE)
                        )
                        HwStatBadge(
                            icon = Icons.Default.Speed,
                            label = "CPU ${hw.cpuCores}C (${hw.cpuLoadPercent}%)",
                            tint = GoldBright
                        )
                        HwStatBadge(
                            icon = Icons.Default.AutoAwesome,
                            label = if (hw.tokensPerSec > 0f) {
                                "${hw.backendLabel} • ${hw.tokensPerSec} t/s"
                            } else {
                                hw.backendLabel
                            },
                            tint = Color(0xFFA78BFA)
                        )
                    }
                }

                TabRow(selectedTabIndex = selectedTab) {
                    Tab(
                        selected = selectedTab == 0,
                        onClick = { selectedTab = 0 },
                        icon = { Icon(Icons.Default.Analytics, contentDescription = null, modifier = Modifier.size(16.dp)) },
                        text = { Text("Analisa App", fontSize = 11.sp) }
                    )
                    Tab(
                        selected = selectedTab == 1,
                        onClick = { selectedTab = 1 },
                        icon = { Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(16.dp)) },
                        text = { Text("Model Lokal", fontSize = 11.sp) }
                    )
                    Tab(
                        selected = selectedTab == 2,
                        onClick = { selectedTab = 2 },
                        icon = { Icon(Icons.Default.RecordVoiceOver, contentDescription = null, modifier = Modifier.size(16.dp)) },
                        text = { Text("Karakter (${castNodes.size})", fontSize = 11.sp) }
                    )
                }

                when (selectedTab) {
                    0 -> {
                        LazyColumn(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            item {
                                OutlinedTextField(
                                    value = agentQuery,
                                    onValueChange = { agentQuery = it },
                                    label = { Text("Perintah / Pertanyaan Hermes AI", fontSize = 12.sp) },
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(12.dp)
                                )
                                Spacer(Modifier.height(8.dp))
                                Row(
                                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    listOf(
                                        "Analisa Aplikasi" to "Analisa performa aplikasi, RAM, katalog Komik/Novel/Movies, & Auto Read",
                                        "Audit Karakter" to "Analisa karakter komik aktif dan pembagian suara pria/wanita/lainnya",
                                        "Cek Storytelling" to "Periksa kualitas alur bahasa storytelling Indonesia di Auto Read"
                                    ).forEach { (chipLabel, q) ->
                                        FilterChip(
                                            selected = agentQuery == q,
                                            onClick = { agentQuery = q },
                                            label = { Text(chipLabel, fontSize = 11.sp) }
                                        )
                                    }
                                }
                                Spacer(Modifier.height(8.dp))
                                Button(
                                    onClick = {
                                        onToggleHermesEnabled(true)
                                        hermesEngine.setHermesEnabled(true)
                                        onToggleAutonomousMode(true)
                                        hermesEngine.setAutonomousAgentActive(
                                            active = true,
                                            statusLabel = "Hermes Autonomous AI aktif menganalisa karakter & dialog komik"
                                        )
                                        scope.launch {
                                            hermesEngine.runAppAnalysisAgent(
                                                userQuery = agentQuery,
                                                comicSourcesCount = comicSourcesCount,
                                                novelSourcesCount = novelSourcesCount,
                                                videoSourcesCount = videoSourcesCount,
                                                comicCountLoaded = comicCountLoaded,
                                                novelCountLoaded = novelCountLoaded,
                                                videoCountLoaded = videoCountLoaded,
                                                historyCount = historyCount,
                                                bookmarksCount = bookmarksCount,
                                                activeSeriesTitle = activeSeriesTitle
                                            )
                                        }
                                    },
                                    enabled = !engineState.isAnalyzingApp,
                                    colors = ButtonDefaults.buttonColors(containerColor = VioletPrimary),
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    if (engineState.isAnalyzingApp) {
                                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = Color.White)
                                        Spacer(Modifier.width(8.dp))
                                    }
                                    Text(
                                        text = if (isAutonomousEnabled && hermesActive) {
                                            "Jalankan & Pertahankan Hermes Autonomous Agent"
                                        } else {
                                            "Jalankan Hermes Autonomous Agent"
                                        },
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                                Spacer(Modifier.height(8.dp))
                                val autonomousActive = hermesActive && (isAutonomousEnabled || engineState.isAutonomousAgentActive)
                                Surface(
                                    color = if (autonomousActive) Color(0xFF064E3B).copy(alpha = 0.55f) else MaterialTheme.colorScheme.surfaceVariant,
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = if (autonomousActive) {
                                                    "Analisa AI Latar Belakang: AKTIF (${engineState.autonomousAnalyzedPagesCount} hal.)"
                                                } else {
                                                    "Analisa AI Latar Belakang: NONAKTIF"
                                                },
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 12.sp,
                                                color = if (autonomousActive) Color(0xFF34D399) else MaterialTheme.colorScheme.onSurface
                                            )
                                            Spacer(Modifier.height(2.dp))
                                            Text(
                                                text = engineState.autonomousStatusLabel.ifBlank {
                                                    "Menganalisa karakter & alur dialog secara otomatis saat komik dibuka agar Auto Read membaca storytelling utuh tanpa terputus."
                                                },
                                                fontSize = 11.sp,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        Spacer(Modifier.width(8.dp))
                                        androidx.compose.material3.Switch(
                                            checked = autonomousActive,
                                            onCheckedChange = { enabled ->
                                                if (enabled) {
                                                    onToggleHermesEnabled(true)
                                                    hermesEngine.setHermesEnabled(true)
                                                }
                                                onToggleAutonomousMode(enabled)
                                                hermesEngine.setAutonomousAgentActive(enabled)
                                            }
                                        )
                                    }
                                }
                            }

                            val report = engineState.latestReport
                            if (report != null) {
                                item {
                                    Surface(
                                        color = MaterialTheme.colorScheme.surfaceVariant,
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable { showThinkTrace = !showThinkTrace }
                                    ) {
                                        Column(modifier = Modifier.padding(12.dp)) {
                                            Text(
                                                text = if (showThinkTrace) "▼ Chain-of-Thought (<think>) • ${report.usedModelLabel}" else "▶ Lihat Chain-of-Thought (<think>) • ${report.usedModelLabel}",
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 12.sp,
                                                color = Color(0xFF22D3EE)
                                            )
                                            AnimatedVisibility(visible = showThinkTrace) {
                                                Text(
                                                    text = report.thinkingTrace,
                                                    fontSize = 11.sp,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    modifier = Modifier.padding(top = 6.dp)
                                                )
                                            }
                                        }
                                    }
                                }

                                items(report.toolSteps) { step ->
                                    Card(
                                        shape = RoundedCornerShape(12.dp),
                                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                                    ) {
                                        Column(modifier = Modifier.padding(12.dp)) {
                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                Icon(
                                                    Icons.Default.CheckCircle,
                                                    contentDescription = null,
                                                    tint = Color(0xFF10B981),
                                                    modifier = Modifier.size(15.dp)
                                                )
                                                Spacer(Modifier.width(6.dp))
                                                Text(
                                                    text = "<tool: ${step.toolName}>",
                                                    fontWeight = FontWeight.Bold,
                                                    fontSize = 12.sp,
                                                    color = GoldBright
                                                )
                                            }
                                            Spacer(Modifier.height(4.dp))
                                            Text(step.outputSummary, fontSize = 12.sp)
                                        }
                                    }
                                }

                                item {
                                    Card(
                                        shape = RoundedCornerShape(14.dp),
                                        colors = CardDefaults.cardColors(containerColor = Color(0xFF1A143A))
                                    ) {
                                        Column(modifier = Modifier.padding(14.dp)) {
                                            Text(
                                                text = "Ringkasan Hermes AI",
                                                color = GoldBright,
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 14.sp
                                            )
                                            Spacer(Modifier.height(6.dp))
                                            Text(
                                                text = report.finalAnswer,
                                                color = Color.White,
                                                fontSize = 13.sp,
                                                lineHeight = 19.sp
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    1 -> {
                        LazyColumn(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            if (engineState.isLoadingModel) {
                                item {
                                    Card(
                                        shape = RoundedCornerShape(12.dp),
                                        colors = CardDefaults.cardColors(containerColor = Color(0xFF141B3A))
                                    ) {
                                        Column(modifier = Modifier.padding(12.dp)) {
                                            Text(
                                                text = engineState.loadStatusMessage,
                                                color = Color.White,
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.SemiBold
                                            )
                                            Spacer(Modifier.height(6.dp))
                                            LinearProgressIndicator(
                                                progress = { engineState.loadProgress },
                                                color = Color(0xFF22D3EE),
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .height(6.dp)
                                                    .clip(RoundedCornerShape(4.dp))
                                            )
                                        }
                                    }
                                }
                            }

                            items(hermesEngine.modelCatalog, key = { it.id }) { spec ->
                                val isSelected = engineState.selectedModelId == spec.id
                                val isRecommended = spec.id == hw.recommendedModelId || spec.isBuiltInInstant
                                Card(
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .border(
                                            width = if (isSelected) 1.5.dp else 0.5.dp,
                                            color = if (isSelected) Color(0xFF22D3EE) else MaterialTheme.colorScheme.outlineVariant,
                                            shape = RoundedCornerShape(14.dp)
                                        )
                                ) {
                                    Column(modifier = Modifier.padding(12.dp)) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(spec.displayName, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                                                Text(
                                                    text = "${spec.sizeLabel} • ${spec.backend} • Min RAM ${spec.minRamGb} GB",
                                                    fontSize = 11.sp,
                                                    color = GoldBright
                                                )
                                            }
                                            if (isRecommended) {
                                                Surface(
                                                    color = VioletPrimary.copy(alpha = 0.2f),
                                                    shape = RoundedCornerShape(6.dp)
                                                ) {
                                                    Text(
                                                        text = spec.category,
                                                        fontSize = 10.sp,
                                                        color = Color(0xFFA78BFA),
                                                        fontWeight = FontWeight.Bold,
                                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp)
                                                    )
                                                }
                                            }
                                        }
                                        Spacer(Modifier.height(6.dp))
                                        Text(
                                            text = spec.description,
                                            fontSize = 12.sp,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        Spacer(Modifier.height(8.dp))
                                        Button(
                                            onClick = {
                                                onSelectModelId(spec.id)
                                                hermesEngine.selectOrLoadModel(spec.id)
                                            },
                                            enabled = !engineState.isLoadingModel,
                                            colors = ButtonDefaults.buttonColors(
                                                containerColor = if (isSelected) Color(0xFF0E7490) else VioletPrimary
                                            ),
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Text(
                                                text = when {
                                                    isSelected && spec.isBuiltInInstant -> "Aktif (Instan Siap)"
                                                    isSelected && engineState.isWebLlmLoaded -> "Aktif di Memori Lokal"
                                                    spec.isBuiltInInstant -> "Pakai Mode Instan"
                                                    else -> "Unduh & Aktifkan Lokal (${spec.sizeLabel})"
                                                },
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    else -> {
                        if (castNodes.isEmpty()) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(24.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "Belum ada karakter terekam di Character Memory Hub.\n\nBuka bab komik apa saja dan aktifkan Auto Read / AI OCR agar Magi + Face/Body Re-ID mendeteksi karakter pria, wanita, anak, tetua, dan monster secara otomatis.",
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    fontSize = 13.sp
                                )
                            }
                        } else {
                            LazyColumn(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                items(castNodes, key = { it.clusterId }) { node ->
                                    Card(shape = RoundedCornerShape(12.dp)) {
                                        Column(modifier = Modifier.padding(12.dp)) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                modifier = Modifier.fillMaxWidth()
                                            ) {
                                                Text(
                                                    text = "${node.displayName} (${node.clusterId})",
                                                    fontWeight = FontWeight.Bold,
                                                    fontSize = 14.sp
                                                )
                                                Surface(
                                                    color = VioletPrimary.copy(alpha = 0.22f),
                                                    shape = RoundedCornerShape(6.dp)
                                                ) {
                                                    Text(
                                                        text = "${node.speakerRole.label} • ${node.dominantEmotion.label}",
                                                        color = GoldBright,
                                                        fontSize = 10.sp,
                                                        fontWeight = FontWeight.Bold,
                                                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                                                    )
                                                }
                                            }
                                            if (node.visualSummary.isNotBlank()) {
                                                Spacer(Modifier.height(4.dp))
                                                Text(
                                                    text = "Visual Re-ID: ${node.visualSummary}",
                                                    fontSize = 11.sp,
                                                    color = Color(0xFF22D3EE)
                                                )
                                            }
                                            if (node.recentLines.isNotEmpty()) {
                                                Spacer(Modifier.height(4.dp))
                                                Text(
                                                    text = "Dialog terakhir: \"${node.recentLines.last()}\"",
                                                    fontSize = 12.sp,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    maxLines = 2,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                            Spacer(Modifier.height(4.dp))
                                            Text(
                                                text = "Salience Memori: ${String.format(Locale.US, "%.2f", node.salience)}",
                                                fontSize = 10.sp,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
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

@Composable
private fun HwStatBadge(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    tint: Color
) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(14.dp))
        Text(text = label, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
    }
}
