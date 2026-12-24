package com.fh.multimedia.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.LibraryBooks
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.PictureInPictureAlt
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fh.multimedia.R
import com.fh.multimedia.data.model.AppThemeMode
import com.fh.multimedia.ui.theme.CyanAccent
import com.fh.multimedia.ui.theme.GoldBright
import com.fh.multimedia.ui.theme.VioletPrimary

/**
 * Top application bar featuring the FH Multimedia futuristic badge, title,
 * Popup/PiP mode trigger, theme toggle, Hermes AI Studio button, and Settings button.
 *
 * @param modifier Modifier applied to the TopAppBar container.
 * @param themeMode Active Dark or Light OLED theme mode.
 * @param isPopupActive Whether PiP or floating overlay popup is active.
 * @param onToggleTheme Callback to toggle Dark/Light theme.
 * @param onOpenAiStudio Callback to open Hermes AI Studio.
 * @param onOpenPopupMenu Callback to open Popup/PiP controls.
 * @param onOpenSettings Callback to open Settings sheet.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FhMultimediaTopBar(
    modifier: Modifier = Modifier,
    themeMode: AppThemeMode,
    isPopupActive: Boolean = false,
    onToggleTheme: () -> Unit,
    onOpenAiStudio: () -> Unit = {},
    onOpenPopupMenu: () -> Unit = {},
    onOpenSettings: () -> Unit
) {
    val haptics = LocalHapticFeedback.current
    val popupTint by animateColorAsState(
        targetValue = if (isPopupActive) GoldBright else MaterialTheme.colorScheme.onSurfaceVariant,
        animationSpec = tween(200),
        label = "popupIconTint"
    )

    TopAppBar(
        colors = TopAppBarDefaults.topAppBarColors(
            containerColor = MaterialTheme.colorScheme.background.copy(alpha = 0.96f)
        ),
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(36.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .border(
                            width = 1.dp,
                            brush = Brush.linearGradient(listOf(CyanAccent, VioletPrimary, GoldBright)),
                            shape = RoundedCornerShape(10.dp)
                        )
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.ic_fh_brand_badge),
                        contentDescription = stringResource(R.string.desc_fh_logo),
                        modifier = Modifier.fillMaxSize()
                    )
                }
                Spacer(Modifier.width(10.dp))
                Column {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = "FH ",
                            style = MaterialTheme.typography.titleLarge,
                            color = CyanAccent,
                            fontWeight = FontWeight.ExtraBold,
                            maxLines = 1
                        )
                        Text(
                            text = "Multimedia",
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onBackground,
                            fontWeight = FontWeight.ExtraBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.LibraryBooks,
                            contentDescription = null,
                            tint = CyanAccent,
                            modifier = Modifier.size(10.dp)
                        )
                        Text("Komik", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text("•", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.MenuBook,
                            contentDescription = null,
                            tint = VioletPrimary,
                            modifier = Modifier.size(10.dp)
                        )
                        Text("Novel", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text("•", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Icon(
                            imageVector = Icons.Default.PlayCircle,
                            contentDescription = null,
                            tint = GoldBright,
                            modifier = Modifier.size(10.dp)
                        )
                        Text("Movies", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        },
        actions = {
            IconButton(
                onClick = {
                    haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
                    onOpenPopupMenu()
                }
            ) {
                Icon(
                    imageVector = Icons.Default.PictureInPictureAlt,
                    contentDescription = stringResource(R.string.desc_popup_mode),
                    tint = popupTint
                )
            }
            IconButton(
                onClick = {
                    haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
                    onToggleTheme()
                }
            ) {
                Icon(
                    imageVector = if (themeMode == AppThemeMode.DARK) Icons.Default.LightMode else Icons.Default.DarkMode,
                    contentDescription = stringResource(R.string.desc_theme_toggle),
                    tint = if (themeMode == AppThemeMode.DARK) GoldBright else MaterialTheme.colorScheme.primary
                )
            }
            IconButton(
                onClick = {
                    haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
                    onOpenAiStudio()
                }
            ) {
                Icon(
                    imageVector = Icons.Default.Psychology,
                    contentDescription = stringResource(R.string.desc_hermes_studio),
                    tint = CyanAccent
                )
            }
            IconButton(
                onClick = {
                    haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
                    onOpenSettings()
                }
            ) {
                Icon(
                    imageVector = Icons.Default.Settings,
                    contentDescription = stringResource(R.string.desc_settings)
                )
            }
        },
        modifier = modifier
    )
}
