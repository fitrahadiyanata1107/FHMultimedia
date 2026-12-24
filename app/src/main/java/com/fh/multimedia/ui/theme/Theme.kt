package com.fh.multimedia.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

val CyanAccent = Color(0xFF22D3EE)
val VioletPrimary = Color(0xFF8B5CF6)
val VioletDeep = Color(0xFF6D28D9)
val VioletGlow = Color(0xFFA78BFA)
val GoldAccent = Color(0xFFF59E0B)
val GoldBright = Color(0xFFFACC15)
val EmeraldSafe = Color(0xFF10B981)
val AmberSuggestive = Color(0xFFF59E0B)
val RoseAdult = Color(0xFFF43F5E)

private val DarkOledVioletScheme = darkColorScheme(
    primary = VioletPrimary,
    onPrimary = Color.White,
    primaryContainer = Color(0xFF271754),
    onPrimaryContainer = Color(0xFFEDE9FE),
    secondary = CyanAccent,
    onSecondary = Color(0xFF061A24),
    secondaryContainer = Color(0xFF0E2B3D),
    onSecondaryContainer = Color(0xFFA5F3FC),
    tertiary = GoldBright,
    onTertiary = Color(0xFF1F1602),
    tertiaryContainer = Color(0xFF332606),
    onTertiaryContainer = Color(0xFFFEF08A),
    background = Color(0xFF07070D),
    onBackground = Color(0xFFF8FAFC),
    surface = Color(0xFF0E0E1A),
    onSurface = Color(0xFFF1F5F9),
    surfaceVariant = Color(0xFF1A1A2E),
    onSurfaceVariant = Color(0xFFA0A8C3),
    surfaceContainerLowest = Color(0xFF05050A),
    surfaceContainerLow = Color(0xFF10101D),
    surfaceContainer = Color(0xFF151526),
    surfaceContainerHigh = Color(0xFF1C1C32),
    surfaceContainerHighest = Color(0xFF252540),
    outline = Color(0xFF333554),
    outlineVariant = Color(0xFF22243A),
    error = RoseAdult,
    onError = Color.White
)

private val LightOledVioletScheme = lightColorScheme(
    primary = VioletDeep,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFEDE9FE),
    onPrimaryContainer = Color(0xFF2E1065),
    secondary = Color(0xFF0891B2),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFCFFAFE),
    onSecondaryContainer = Color(0xFF083344),
    tertiary = Color(0xFFD97706),
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFFEF3C7),
    onTertiaryContainer = Color(0xFF78350F),
    background = Color(0xFFF6F7FB),
    onBackground = Color(0xFF0F172A),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF1E293B),
    surfaceVariant = Color(0xFFEEF1F8),
    onSurfaceVariant = Color(0xFF475569),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFF8FAFC),
    surfaceContainer = Color(0xFFF1F5F9),
    surfaceContainerHigh = Color(0xFFE7ECF5),
    surfaceContainerHighest = Color(0xFFDDE4F0),
    outline = Color(0xFFCBD5E1),
    outlineVariant = Color(0xFFE2E8F0),
    error = Color(0xFFDC2626),
    onError = Color.White
)

private val AppTypography = Typography(
    headlineLarge = TextStyle(fontSize = 26.sp, fontWeight = FontWeight.ExtraBold, lineHeight = 32.sp),
    headlineMedium = TextStyle(fontSize = 21.sp, fontWeight = FontWeight.Bold, lineHeight = 27.sp),
    titleLarge = TextStyle(fontSize = 18.sp, fontWeight = FontWeight.Bold, lineHeight = 24.sp),
    titleMedium = TextStyle(fontSize = 15.sp, fontWeight = FontWeight.SemiBold, lineHeight = 20.sp),
    bodyLarge = TextStyle(fontSize = 15.sp, lineHeight = 22.sp),
    bodyMedium = TextStyle(fontSize = 13.sp, lineHeight = 19.sp),
    labelMedium = TextStyle(fontSize = 11.sp, fontWeight = FontWeight.SemiBold, lineHeight = 14.sp)
)

/**
 * Material 3 OLED Violet & Cyan-Gold theme for FH Multimedia.
 *
 * @param darkTheme Whether to apply the Dark OLED Violet scheme or Light scheme.
 * @param content Composable hierarchy rendered within this theme.
 */
@Composable
fun FhMultimediaTheme(
    darkTheme: Boolean = true,
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkOledVioletScheme else LightOledVioletScheme,
        typography = AppTypography,
        content = content
    )
}
