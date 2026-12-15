package com.somesh.arnav.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

/** App palette: deep navy surfaces, mint for the route, amber for turns. */
object ArColors {
    val Night = Color(0xFF0A0F1C)
    val Surface = Color(0xFF121A2B)
    val SurfaceHigh = Color(0xFF1A2438)
    val Outline = Color(0xFF2A3650)
    val Mint = Color(0xFF34E0B8)
    val MintDeep = Color(0xFF0FA889)
    val Amber = Color(0xFFFFB547)
    val Coral = Color(0xFFFF6B6B)
    val TextHigh = Color(0xFFF3F6FC)
    val TextMid = Color(0xFFA9B4C9)
    val TextLow = Color(0xFF6E7A92)

    /** Translucent panel over the camera image. */
    val Glass = Color(0xCC0A0F1C)
}

private val scheme = darkColorScheme(
    primary = ArColors.Mint,
    onPrimary = ArColors.Night,
    primaryContainer = ArColors.MintDeep,
    onPrimaryContainer = ArColors.TextHigh,
    secondary = ArColors.Amber,
    onSecondary = ArColors.Night,
    background = ArColors.Night,
    onBackground = ArColors.TextHigh,
    surface = ArColors.Surface,
    onSurface = ArColors.TextHigh,
    surfaceVariant = ArColors.SurfaceHigh,
    onSurfaceVariant = ArColors.TextMid,
    surfaceContainer = ArColors.Surface,
    surfaceContainerHigh = ArColors.SurfaceHigh,
    surfaceContainerHighest = ArColors.SurfaceHigh,
    outline = ArColors.Outline,
    outlineVariant = ArColors.Outline,
    error = ArColors.Coral,
)

private val base = Typography()
private val typography = Typography(
    displaySmall = base.displaySmall.copy(fontWeight = FontWeight.Bold, letterSpacing = (-0.5).sp),
    headlineMedium = base.headlineMedium.copy(fontWeight = FontWeight.Bold, letterSpacing = (-0.25).sp),
    headlineSmall = base.headlineSmall.copy(fontWeight = FontWeight.SemiBold),
    titleLarge = base.titleLarge.copy(fontWeight = FontWeight.SemiBold),
    titleMedium = base.titleMedium.copy(fontWeight = FontWeight.SemiBold),
    labelLarge = base.labelLarge.copy(fontWeight = FontWeight.SemiBold, letterSpacing = 0.2.sp),
    labelSmall = TextStyle(fontSize = 11.sp, fontWeight = FontWeight.Medium, letterSpacing = 0.4.sp),
)

@Composable
fun ArNavigatorTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = scheme, typography = typography, content = content)
}
