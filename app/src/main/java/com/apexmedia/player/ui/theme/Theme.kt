package com.apexmedia.player.ui.theme

import android.os.Build
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.apexmedia.player.core.model.ThemePreset

val ObsidianBg = Color(0xFF070A10)
val TrueOledBlack = Color(0xFF000000)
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

val LocalGlassOpacity = staticCompositionLocalOf { 0.72f }
val LocalCompactDensity = staticCompositionLocalOf { false }

private val ObsidianColorScheme = darkColorScheme(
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

private val TrueOledColorScheme = ObsidianColorScheme.copy(
    background = TrueOledBlack,
    surface = Color(0xFF07090E),
    surfaceVariant = Color(0xFF121722),
    outline = Color(0xFF1E2638)
)

private val EmeraldStudioColorScheme = ObsidianColorScheme.copy(
    primary = EmeraldSuccess,
    onPrimary = Color(0xFF022619),
    primaryContainer = Color(0xFF064E3B),
    onPrimaryContainer = Color(0xFFD1FAE5),
    secondary = Color(0xFF2DD4BF),
    secondaryContainer = Color(0xFF134E4A),
    background = Color(0xFF050B09),
    surface = Color(0xFF0E1916),
    surfaceVariant = Color(0xFF162621)
)

private val CrimsonTheaterColorScheme = ObsidianColorScheme.copy(
    primary = Color(0xFFF43F5E),
    onPrimary = Color(0xFF2E040C),
    primaryContainer = Color(0xFF6B1023),
    onPrimaryContainer = Color(0xFFFFE4E6),
    secondary = FlameBoost,
    secondaryContainer = Color(0xFF5C280B),
    background = Color(0xFF0B0608),
    surface = Color(0xFF190F14),
    surfaceVariant = Color(0xFF271720)
)

private val GoldRoyalColorScheme = ObsidianColorScheme.copy(
    primary = AmberHighlight,
    onPrimary = Color(0xFF2B1B00),
    primaryContainer = Color(0xFF573B07),
    onPrimaryContainer = Color(0xFFFEF3C7),
    secondary = Color(0xFFFDE68A),
    secondaryContainer = Color(0xFF453008),
    background = Color(0xFF090806),
    surface = Color(0xFF17140E),
    surfaceVariant = Color(0xFF241F15)
)

fun colorSchemeForPreset(preset: ThemePreset): ColorScheme = when (preset) {
    ThemePreset.OLED_BLACK -> TrueOledColorScheme
    ThemePreset.OBSIDIAN_CINEMA -> ObsidianColorScheme
    ThemePreset.EMERALD_STUDIO -> EmeraldStudioColorScheme
    ThemePreset.CRIMSON_THEATER -> CrimsonTheaterColorScheme
    ThemePreset.GOLD_ROYAL -> GoldRoyalColorScheme
    ThemePreset.DYNAMIC_YOU -> ObsidianColorScheme
}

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
fun ApexMediaTheme(
    preset: ThemePreset = ThemePreset.OBSIDIAN_CINEMA,
    glassOpacity: Float = 0.72f,
    compactDensity: Boolean = false,
    content: @Composable () -> Unit
) {
    val context = LocalContext.current
    val resolvedScheme = if (preset == ThemePreset.DYNAMIC_YOU && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        dynamicDarkColorScheme(context).copy(background = TrueOledBlack)
    } else {
        colorSchemeForPreset(preset)
    }

    CompositionLocalProvider(
        LocalGlassOpacity provides glassOpacity.coerceIn(0.35f, 0.96f),
        LocalCompactDensity provides compactDensity
    ) {
        MaterialTheme(
            colorScheme = resolvedScheme,
            typography = ApexTypography,
            content = content
        )
    }
}
