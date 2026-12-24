package com.apexmedia.player.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

val ObsidianBg = Color(0xFF070A10)
val SlateSurface = Color(0xFF111726)
val SlateSurfaceHigh = Color(0xFF1B2438)
val GlassDark = Color(0xBD090E18)
val GlassBorder = Color(0x26FFFFFF)
val SkyAccent = Color(0xFF38BDF8)
val VioletAccent = Color(0xFFA78BFA)
val FlameBoost = Color(0xFFFB923C)
val AmberHighlight = Color(0xFFFBBF24)
val EmeraldSuccess = Color(0xFF34D399)
val RoseDanger = Color(0xFFFB7185)
val TextPrimary = Color(0xFFF8FAFC)
val TextMuted = Color(0xFF94A3B8)

private val ApexDarkColorScheme = darkColorScheme(
    primary = SkyAccent,
    onPrimary = Color(0xFF031B29),
    primaryContainer = Color(0xFF0E3A59),
    onPrimaryContainer = Color(0xFFE0F2FE),
    secondary = VioletAccent,
    onSecondary = Color(0xFF1E1340),
    secondaryContainer = Color(0xFF2E225C),
    onSecondaryContainer = Color(0xFFEDE9FE),
    tertiary = FlameBoost,
    onTertiary = Color(0xFF2B1200),
    background = ObsidianBg,
    onBackground = TextPrimary,
    surface = SlateSurface,
    onSurface = TextPrimary,
    surfaceVariant = SlateSurfaceHigh,
    onSurfaceVariant = TextMuted,
    outline = Color(0xFF2A3650),
    error = RoseDanger,
    onError = Color(0xFF2A040C)
)

private val ApexTypography = Typography(
    headlineLarge = TextStyle(
        fontWeight = FontWeight.ExtraBold,
        fontSize = 28.sp,
        lineHeight = 34.sp,
        letterSpacing = (-0.5).sp
    ),
    headlineMedium = TextStyle(
        fontWeight = FontWeight.Bold,
        fontSize = 23.sp,
        lineHeight = 29.sp,
        letterSpacing = (-0.3).sp
    ),
    titleLarge = TextStyle(
        fontWeight = FontWeight.Bold,
        fontSize = 19.sp,
        lineHeight = 25.sp
    ),
    titleMedium = TextStyle(
        fontWeight = FontWeight.SemiBold,
        fontSize = 15.sp,
        lineHeight = 21.sp
    ),
    bodyLarge = TextStyle(
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 20.sp
    ),
    bodyMedium = TextStyle(
        fontWeight = FontWeight.Normal,
        fontSize = 13.sp,
        lineHeight = 18.sp
    ),
    labelMedium = TextStyle(
        fontWeight = FontWeight.SemiBold,
        fontSize = 12.sp,
        lineHeight = 16.sp
    ),
    labelSmall = TextStyle(
        fontWeight = FontWeight.SemiBold,
        fontSize = 10.sp,
        lineHeight = 13.sp,
        letterSpacing = 0.2.sp
    )
)

@Composable
fun ApexMediaTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = ApexDarkColorScheme,
        typography = ApexTypography,
        content = content
    )
}
