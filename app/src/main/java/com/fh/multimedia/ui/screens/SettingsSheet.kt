package com.fh.multimedia.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fh.multimedia.R
import com.fh.multimedia.ai.ComicTtsManager
import com.fh.multimedia.ai.SherpaNeuralTtsEngine
import com.fh.multimedia.ai.SherpaUiState
import com.fh.multimedia.data.constants.FilterConstants
import com.fh.multimedia.data.model.AppThemeMode
import com.fh.multimedia.data.model.DEFAULT_OPTIONAL_GEMINI_API_KEY
import com.fh.multimedia.data.model.DnsMode
import com.fh.multimedia.data.model.LlmProvider
import com.fh.multimedia.data.model.OcrScript
import com.fh.multimedia.data.model.ReaderMode
import com.fh.multimedia.data.model.SpeakerRole
import com.fh.multimedia.data.model.TtsEngineMode
import com.fh.multimedia.data.model.UserPreferences
import com.fh.multimedia.data.model.VoiceEmotion
import com.fh.multimedia.data.sync.AccountCloudSyncManager
import com.fh.multimedia.data.sync.AccountSyncUiState
import com.fh.multimedia.data.update.GitHubOtaUpdater
import com.fh.multimedia.ui.components.AppUpdateCard
import com.fh.multimedia.ui.components.ExpandableSectionCard
import com.fh.multimedia.ui.theme.CyanAccent
import com.fh.multimedia.ui.theme.EmeraldSafe
import com.fh.multimedia.ui.theme.VioletPrimary
import com.fh.multimedia.ui.viewmodel.MainViewModel
import kotlinx.coroutines.launch
import java.util.Locale
import kotlin.math.abs
import kotlin.math.round

/**
 * Edge-to-edge Material 3 Settings Bottom Sheet with zero edge clipping,
 * latest Google Account Identity Sign-In UI, Encrypted DNS, Multi-Tier TTS, OCR, and Hermes AI controls.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SettingsSheet(
    modifier: Modifier = Modifier,
    viewModel: MainViewModel,
    syncManager: AccountCloudSyncManager? = null,
    ttsManager: ComicTtsManager? = null,
    otaUpdater: GitHubOtaUpdater? = null,
    onGoogleAccountSignInClick: () -> Unit = {},
    onPreviewExpressiveTts: (SpeakerRole, VoiceEmotion) -> Unit = { _, _ -> },
    onOpenAiStudio: () -> Unit = {},
    onDismiss: () -> Unit
) {
    val prefs by viewModel.preferences.collectAsStateWithLifecycle()
    val syncState = syncManager?.state?.collectAsStateWithLifecycle()?.value ?: AccountSyncUiState(
        isSignedIn = prefs.isGoogleSignedIn(),
        email = prefs.googleAccountEmail,
        displayName = prefs.googleAccountName
    )
    val sherpaState by (ttsManager?.sherpaState?.collectAsStateWithLifecycle()
        ?: remember { mutableStateOf(SherpaUiState()) })

    val scope = rememberCoroutineScope()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    var showManualEmailInput by remember { mutableStateOf(false) }
    var manualEmailText by remember { mutableStateOf(prefs.googleAccountEmail) }
    var expandDns by remember { mutableStateOf(true) }
    var expandTts by remember { mutableStateOf(true) }
    var expandAi by remember { mutableStateOf(false) }
    var expandReader by remember { mutableStateOf(false) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        contentWindowInsets = { WindowInsets(0) },
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        modifier = modifier
    ) {
        Column(modifier = Modifier.fillMaxWidth().imePadding()) {
            // Sticky Header
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 4.dp)
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.title_settings),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Sinkronisasi Google, DNS Anti-Iklan, TTS 3-Lapis & OCR",
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(onClick = onDismiss) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = stringResource(R.string.action_close)
                    )
                }
            }

            LazyColumn(
                contentPadding = PaddingValues(
                    start = 16.dp,
                    end = 16.dp,
                    top = 10.dp,
                    bottom = 28.dp + navBottom
                ),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                // 1. Modern Material 3 Google Account & Cross-Device Sync Card
                item {
                    Surface(
                        shape = RoundedCornerShape(22.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.padding(16.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .size(44.dp)
                                        .clip(CircleShape)
                                        .background(
                                            Brush.linearGradient(listOf(CyanAccent, VioletPrimary))
                                        )
                                ) {
                                    Icon(
                                        imageVector = if (syncState.isSignedIn || prefs.isGoogleSignedIn()) {
                                            Icons.Default.VerifiedUser
                                        } else {
                                            Icons.Default.AccountCircle
                                        },
                                        contentDescription = null,
                                        tint = Color.White,
                                        modifier = Modifier.size(24.dp)
                                    )
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = if (syncState.isSignedIn || prefs.isGoogleSignedIn()) {
                                            syncState.displayName.ifBlank { prefs.googleAccountName.ifBlank { "Akun Google Terhubung" } }
                                        } else {
                                            "Akun Google & Cloud Sync"
                                        },
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = if (syncState.isSignedIn || prefs.isGoogleSignedIn()) {
                                            syncState.email.ifBlank { prefs.googleAccountEmail }
                                        } else {
                                            "Sinkronkan riwayat, bookmark & progres tonton lintas perangkat"
                                        },
                                        fontSize = 11.sp,
                                        color = if (syncState.isSignedIn || prefs.isGoogleSignedIn()) {
                                            EmeraldSafe
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        },
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }

                            if (syncState.isSignedIn || prefs.isGoogleSignedIn()) {
                                Text(
                                    text = syncState.statusMessage,
                                    fontSize = 11.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Button(
                                        onClick = { scope.launch { syncManager?.syncNow(silent = false) } },
                                        enabled = !syncState.isSyncing,
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.CloudSync,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(Modifier.width(6.dp))
                                        Text(
                                            text = if (syncState.isSyncing) "Menyinkronkan..." else "Sinkron Sekarang",
                                            fontSize = 12.sp
                                        )
                                    }
                                    OutlinedButton(
                                        onClick = { scope.launch { syncManager?.signOutGoogleAccount() } },
                                        shape = RoundedCornerShape(12.dp)
                                    ) {
                                        Text("Keluar", fontSize = 12.sp)
                                    }
                                }
                                ToggleRow(
                                    title = "Auto Sinkron History & Bookmark",
                                    checked = prefs.isAutoCloudSyncEnabled(),
                                    onCheckedChange = { auto ->
                                        viewModel.updatePreferences { it.copy(autoCloudSync = auto) }
                                    }
                                )
                                OutlinedTextField(
                                    value = prefs.cloudSyncUrl,
                                    onValueChange = { url ->
                                        viewModel.updatePreferences { it.copy(cloudSyncUrl = url) }
                                    },
                                    label = { Text("Cloud Sync URL Opsional (Firebase/Worker)", fontSize = 11.sp) },
                                    singleLine = true,
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.fillMaxWidth()
                                )
                            } else {
                                Button(
                                    onClick = onGoogleAccountSignInClick,
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = Color.White,
                                        contentColor = Color(0xFF0F172A)
                                    ),
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(
                                        text = "Lanjutkan dengan Google",
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 13.sp
                                    )
                                }
                                TextButton(
                                    onClick = { showManualEmailInput = !showManualEmailInput },
                                    modifier = Modifier.align(Alignment.End)
                                ) {
                                    Text(
                                        text = if (showManualEmailInput) "Tutup Input Email" else "Masukkan Email Google Manual",
                                        fontSize = 11.sp
                                    )
                                }
                                if (showManualEmailInput) {
                                    OutlinedTextField(
                                        value = manualEmailText,
                                        onValueChange = { manualEmailText = it },
                                        label = { Text("Email Google (nama@gmail.com)", fontSize = 11.sp) },
                                        singleLine = true,
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                    Button(
                                        onClick = {
                                            val clean = manualEmailText.trim()
                                            if (clean.contains("@")) {
                                                scope.launch {
                                                    syncManager?.signInGoogleAccount(clean, clean.substringBefore("@"))
                                                }
                                                showManualEmailInput = false
                                            }
                                        },
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Text("Hubungkan & Sinkronkan", fontSize = 12.sp)
                                    }
                                }
                            }
                        }
                    }
                }

                // 2. Encrypted DNS & AdBlocker
                item {
                    ExpandableSectionCard(
                        title = "Encrypted DNS (DoH) & Anti-Iklan",
                        subtitle = prefs.dnsMode.label,
                        expanded = expandDns,
                        onToggleExpand = { expandDns = !expandDns }
                    ) {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            DnsMode.entries.forEach { mode ->
                                FilterChip(
                                    selected = prefs.dnsMode == mode,
                                    onClick = { viewModel.updatePreferences { it.copy(dnsMode = mode) } },
                                    label = { Text(mode.label, fontSize = 11.sp) }
                                )
                            }
                        }
                        ToggleRow(
                            title = "Tema Gelap OLED Violet",
                            checked = prefs.themeMode == AppThemeMode.DARK,
                            onCheckedChange = { dark ->
                                viewModel.updatePreferences {
                                    it.copy(themeMode = if (dark) AppThemeMode.DARK else AppThemeMode.LIGHT)
                                }
                            }
                        )
                    }
                }

                // 3. Multi-Tier TTS & Sherpa-ONNX
                item {
                    val activeTtsMode = prefs.resolvedTtsEngineMode()
                    ExpandableSectionCard(
                        title = "Mesin Suara TTS Multi-Tier",
                        subtitle = "${activeTtsMode.badge} • ${String.format(Locale.US, "%.2fx", prefs.ttsRate.coerceIn(0.70f, 2.25f))}",
                        expanded = expandTts,
                        onToggleExpand = { expandTts = !expandTts }
                    ) {
                        Text(
                            text = "${activeTtsMode.badge} • ${activeTtsMode.description}",
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            TtsEngineMode.entries.forEach { mode ->
                                FilterChip(
                                    selected = activeTtsMode == mode,
                                    onClick = {
                                        viewModel.updatePreferences {
                                            it.copy(ttsEngineMode = mode.name, ttsModeCustomized = true)
                                        }
                                    },
                                    label = { Text(mode.label, fontSize = 11.sp) }
                                )
                            }
                        }

                        var showTtsApiKey by remember { mutableStateOf(false) }
                        val currentTtsKey = prefs.ttsCloudApiKey.orEmpty()
                        val isUsingDefaultKey = currentTtsKey == DEFAULT_OPTIONAL_GEMINI_API_KEY
                        OutlinedTextField(
                            value = currentTtsKey,
                            onValueChange = { key ->
                                viewModel.updatePreferences {
                                    it.copy(ttsCloudApiKey = key.trim(), ttsKeyCustomized = true)
                                }
                            },
                            label = {
                                Text(
                                    when (activeTtsMode) {
                                        TtsEngineMode.OPENAI_ACTOR_TTS -> "API Key OpenAI TTS (opsional)"
                                        TtsEngineMode.ELEVENLABS_TTS -> "API Key ElevenLabs (opsional)"
                                        else -> "API Key Gemini TTS (opsional)"
                                    },
                                    fontSize = 11.sp
                                )
                            },
                            visualTransformation = if (showTtsApiKey) VisualTransformation.None else PasswordVisualTransformation(),
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            FilterChip(
                                selected = showTtsApiKey,
                                onClick = { showTtsApiKey = !showTtsApiKey },
                                label = { Text(if (showTtsApiKey) "Sembunyikan" else "Lihat Key", fontSize = 10.sp) }
                            )
                            FilterChip(
                                selected = isUsingDefaultKey,
                                onClick = {
                                    viewModel.updatePreferences {
                                        it.copy(
                                            ttsCloudApiKey = DEFAULT_OPTIONAL_GEMINI_API_KEY,
                                            ttsKeyCustomized = false,
                                            ttsEngineMode = if (activeTtsMode == TtsEngineMode.SYSTEM_EXPRESSIVE) {
                                                TtsEngineMode.GEMINI_NATIVE_TTS.name
                                            } else {
                                                it.ttsEngineMode
                                            }
                                        )
                                    }
                                },
                                label = { Text("Reset Default", fontSize = 10.sp) }
                            )
                            if (currentTtsKey.isNotBlank()) {
                                FilterChip(
                                    selected = false,
                                    onClick = {
                                        viewModel.updatePreferences {
                                            it.copy(ttsCloudApiKey = "", ttsKeyCustomized = true)
                                        }
                                    },
                                    label = { Text("Kosongkan (Offline)", fontSize = 10.sp) }
                                )
                            }
                        }

                        if (activeTtsMode == TtsEngineMode.SHERPA_NEURAL_OFFLINE) {
                            if (sherpaState.downloadingModelId != null) {
                                LinearProgressIndicator(
                                    progress = { sherpaState.downloadProgress.coerceIn(0f, 1f) },
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                            if (sherpaState.statusMessage.isNotBlank()) {
                                Text(
                                    text = sherpaState.statusMessage,
                                    fontSize = 11.sp,
                                    color = MaterialTheme.colorScheme.secondary
                                )
                            }
                            val selectedPackId = prefs.resolvedSherpaModelId()
                            SherpaNeuralTtsEngine.AVAILABLE_PACKS.forEach { pack ->
                                val isDownloaded = sherpaState.downloadedIds.contains(pack.id)
                                val isDownloadingThis = sherpaState.downloadingModelId == pack.id
                                val isSelected = selectedPackId == pack.id
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = MaterialTheme.colorScheme.surfaceContainer,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        modifier = Modifier.padding(10.dp)
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(pack.title, fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
                                            Text(
                                                "${pack.languageLabel} • ${pack.speakerCountLabel} • ~${pack.approxSizeMb} MB",
                                                fontSize = 10.sp,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        if (isDownloaded) {
                                            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                                FilterChip(
                                                    selected = isSelected,
                                                    onClick = {
                                                        viewModel.updatePreferences {
                                                            it.copy(
                                                                sherpaModelId = pack.id,
                                                                ttsEngineMode = TtsEngineMode.SHERPA_NEURAL_OFFLINE.name
                                                            )
                                                        }
                                                    },
                                                    label = { Text(if (isSelected) "Aktif" else "Pakai", fontSize = 10.sp) }
                                                )
                                                TextButton(
                                                    onClick = { scope.launch { ttsManager?.deleteSherpaModel(pack.id) } }
                                                ) {
                                                    Text("Hapus", fontSize = 10.sp, color = MaterialTheme.colorScheme.error)
                                                }
                                            }
                                        } else {
                                            Button(
                                                enabled = sherpaState.downloadingModelId == null,
                                                onClick = {
                                                    scope.launch {
                                                        val res = ttsManager?.downloadSherpaModel(pack.id)
                                                        if (res?.isSuccess == true) {
                                                            viewModel.updatePreferences {
                                                                it.copy(
                                                                    sherpaModelId = pack.id,
                                                                    ttsEngineMode = TtsEngineMode.SHERPA_NEURAL_OFFLINE.name
                                                                )
                                                            }
                                                        }
                                                    }
                                                }
                                            ) {
                                                Text(
                                                    if (isDownloadingThis) "Mengunduh..." else "Unduh (${pack.approxSizeMb} MB)",
                                                    fontSize = 10.sp
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        Text(
                            text = "Kecepatan Suara TTS: ${String.format(Locale.US, "%.2fx", prefs.ttsRate.coerceIn(0.70f, 2.25f))}",
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 13.sp
                        )
                        Slider(
                            value = prefs.ttsRate.coerceIn(0.70f, 2.25f),
                            onValueChange = { r ->
                                val snapped = round(r * 20f) / 20f
                                ttsManager?.setRate(snapped)
                                viewModel.updatePreferences { it.copy(ttsRate = snapped, ttsRateCustomized = true) }
                            },
                            valueRange = 0.70f..2.25f
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            listOf(1.0f, 1.25f, 1.35f, 1.5f, 1.8f, 2.1f).forEach { preset ->
                                FilterChip(
                                    selected = abs(prefs.ttsRate - preset) < 0.04f,
                                    onClick = {
                                        ttsManager?.setRate(preset)
                                        viewModel.updatePreferences { it.copy(ttsRate = preset, ttsRateCustomized = true) }
                                    },
                                    label = { Text("${preset}x", fontSize = 10.sp) }
                                )
                            }
                        }

                        ToggleRow(
                            title = "Emosi Ekspresif TTS (13 Peran & 12 Emosi)",
                            checked = prefs.isExpressiveTtsEnabled(),
                            onCheckedChange = { enabled ->
                                viewModel.updatePreferences { it.copy(expressiveTtsEnabled = enabled) }
                            }
                        )
                        if (prefs.isExpressiveTtsEnabled()) {
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                listOf(
                                    VoiceEmotion.EXCITED to SpeakerRole.YOUNG_MAN,
                                    VoiceEmotion.ANGRY to SpeakerRole.VILLAIN_MALE,
                                    VoiceEmotion.TENDER to SpeakerRole.ADULT_FEMALE,
                                    VoiceEmotion.WHISPER to SpeakerRole.YOUNG_MAN
                                ).forEach { (emo, role) ->
                                    FilterChip(
                                        selected = false,
                                        onClick = { onPreviewExpressiveTts(role, emo) },
                                        label = { Text("▶ ${emo.label}", fontSize = 10.sp) }
                                    )
                                }
                            }
                        }
                    }
                }

                // 4. Hermes AI, OCR & Storytelling
                item {
                    ExpandableSectionCard(
                        title = "AI Hermes, OCR & LLM Storytelling",
                        subtitle = if (prefs.isHermesEnabled()) prefs.resolvedLlmProvider().label else "Nonaktif (Hemat RAM)",
                        expanded = expandAi,
                        onToggleExpand = { expandAi = !expandAi }
                    ) {
                        ToggleRow(
                            title = "Aktifkan AI Hermes (Matikan untuk hemat RAM)",
                            checked = prefs.isHermesEnabled(),
                            onCheckedChange = { enabled ->
                                viewModel.updatePreferences {
                                    it.copy(
                                        hermesEnabled = enabled,
                                        hermesAutonomousEnabled = if (enabled) it.hermesAutonomousEnabled else false,
                                        useLlmNarrative = enabled
                                    )
                                }
                            }
                        )
                        if (prefs.isHermesEnabled()) {
                            ToggleRow(
                                title = "Analisa Karakter Otomatis di Background",
                                checked = prefs.isHermesAutonomousEnabled(),
                                onCheckedChange = { auto ->
                                    viewModel.updatePreferences { it.copy(hermesAutonomousEnabled = auto) }
                                }
                            )
                        }
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            LlmProvider.entries.forEach { prov ->
                                FilterChip(
                                    selected = prefs.resolvedLlmProvider() == prov,
                                    onClick = {
                                        val defaultModel = when (prov) {
                                            LlmProvider.GEMINI -> "gemini-2.5-flash"
                                            LlmProvider.OPENAI_COMPATIBLE -> "gpt-4o-mini"
                                            LlmProvider.FREE_OPENSOURCE_AI -> "openai-fast"
                                            LlmProvider.OLLAMA_VISION -> "qwen2.5vl:3b"
                                            LlmProvider.LOCAL_HERMES_LLM, LlmProvider.ON_DEVICE_HYBRID -> prefs.llmModel
                                        }
                                        val defaultUrl = if (prov == LlmProvider.OLLAMA_VISION) {
                                            prefs.llmBaseUrl.ifBlank { "http://127.0.0.1:11434/api/chat" }
                                        } else {
                                            prefs.llmBaseUrl
                                        }
                                        viewModel.updatePreferences {
                                            it.copy(llmProvider = prov, llmModel = defaultModel, llmBaseUrl = defaultUrl)
                                        }
                                    },
                                    label = { Text(prov.label, fontSize = 11.sp) }
                                )
                            }
                        }
                        if (prefs.resolvedLlmProvider() == LlmProvider.OLLAMA_VISION) {
                            OutlinedTextField(
                                value = prefs.llmBaseUrl,
                                onValueChange = { url -> viewModel.updatePreferences { it.copy(llmBaseUrl = url) } },
                                label = { Text("Ollama URL (http://127.0.0.1:11434/api/chat)", fontSize = 11.sp) },
                                singleLine = true,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth()
                            )
                            OutlinedTextField(
                                value = prefs.llmModel,
                                onValueChange = { mdl -> viewModel.updatePreferences { it.copy(llmModel = mdl) } },
                                label = { Text("Model Vision (qwen2.5vl:3b)", fontSize = 11.sp) },
                                singleLine = true,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                        OutlinedButton(
                            onClick = {
                                onDismiss()
                                onOpenAiStudio()
                            },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Buka Hermes AI Studio", fontSize = 12.sp)
                        }
                    }
                }

                // 5. Reader & Content Preferences
                item {
                    ExpandableSectionCard(
                        title = "Reader, OCR Script & Filter Konten",
                        subtitle = "${prefs.ocrScript.label} • ${prefs.readerMode.label}",
                        expanded = expandReader,
                        onToggleExpand = { expandReader = !expandReader }
                    ) {
                        Text("Bahasa Target Terjemahan", fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            FilterConstants.translateTargetLanguages.take(8).forEach { lang ->
                                FilterChip(
                                    selected = prefs.targetTranslateLang == lang.id,
                                    onClick = { viewModel.updatePreferences { it.copy(targetTranslateLang = lang.id) } },
                                    label = { Text(lang.label, fontSize = 11.sp) }
                                )
                            }
                        }
                        Text("Skrip OCR Default", fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            OcrScript.entries.forEach { script ->
                                FilterChip(
                                    selected = prefs.ocrScript == script,
                                    onClick = { viewModel.updatePreferences { it.copy(ocrScript = script) } },
                                    label = { Text(script.label, fontSize = 11.sp) }
                                )
                            }
                        }
                        Text("Mode Baca Komik Default", fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            ReaderMode.entries.forEach { mode ->
                                FilterChip(
                                    selected = prefs.readerMode == mode,
                                    onClick = { viewModel.updatePreferences { it.copy(readerMode = mode) } },
                                    label = { Text(mode.label, fontSize = 11.sp) }
                                )
                            }
                        }
                        ToggleRow(
                            title = "Sembunyikan Konten Dewasa (18+)",
                            checked = prefs.hideAdult,
                            onCheckedChange = { hide -> viewModel.updatePreferences { it.copy(hideAdult = hide) } }
                        )
                        ToggleRow(
                            title = "Blur Sampul Dewasa",
                            checked = prefs.blurAdultCovers,
                            onCheckedChange = { blur -> viewModel.updatePreferences { it.copy(blurAdultCovers = blur) } }
                        )
                        ToggleRow(
                            title = "Layar Tetap Menyala Saat Membaca",
                            checked = prefs.keepScreenOn,
                            onCheckedChange = { keep -> viewModel.updatePreferences { it.copy(keepScreenOn = keep) } }
                        )
                        ToggleRow(
                            title = "Hemat Data Gambar",
                            checked = prefs.useDataSaver,
                            onCheckedChange = { saver -> viewModel.updatePreferences { it.copy(useDataSaver = saver) } }
                        )
                    }
                }

                if (otaUpdater != null) {
                    item {
                        AppUpdateCard(updater = otaUpdater)
                    }
                }

                item {
                    Row(
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        TextButton(onClick = { viewModel.updatePreferences { UserPreferences() } }) {
                            Text("Reset ke Default")
                        }
                        Button(
                            onClick = onDismiss,
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Text("Selesai")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ToggleRow(
    modifier: Modifier = Modifier,
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier.fillMaxWidth()
    ) {
        Text(
            text = title,
            fontSize = 13.sp,
            modifier = Modifier.weight(1f).padding(end = 8.dp)
        )
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
