package com.monarchfocus.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.monarchfocus.app.core.theme.BuiltInThemes
import com.monarchfocus.app.core.theme.ThemeSpec

/**
 * Semantic dark OLED palette resolved from the active [ThemeSpec].
 */
@Immutable
data class MonarchPalette(
    val bg: Color,
    val surface: Color,
    val surfaceElevated: Color,
    val primary: Color,
    val secondary: Color,
    val accent: Color,
    val textPrimary: Color,
    val textMuted: Color,
    val success: Color = Color(0xFF10B981),
    val danger: Color = Color(0xFFEF4444),
    val warning: Color = Color(0xFFF59E0B)
) {
    val borderSubtle: Color
        get() = textPrimary.copy(alpha = 0.09f)

    val onPrimary: Color
        get() = if (primary.luminance() > 0.42f) Color(0xFF06080E) else Color.White

    val onSecondary: Color
        get() = if (secondary.luminance() > 0.45f) Color(0xFF06080E) else Color.White
}

/**
 * Safely parses a `#RRGGBB` or `#AARRGGBB` hex string into a Compose [Color],
 * returning [fallback] if the input is malformed.
 */
fun parseHexColor(hex: String, fallback: Color = Color.Black): Color {
    val cleaned = hex.trim().removePrefix("#")
    val argbLong = when (cleaned.length) {
        6 -> cleaned.toLongOrNull(16)?.or(0xFF000000L)
        8 -> cleaned.toLongOrNull(16)
        else -> null
    } ?: return fallback
    return Color(argbLong)
}

/**
 * Converts a serializable [ThemeSpec] into a safe [MonarchPalette].
 */
fun ThemeSpec.toMonarchPalette(): MonarchPalette {
    return MonarchPalette(
        bg = parseHexColor(bgHex, Color.Black),
        surface = parseHexColor(surfaceHex, Color(0xFF0F1420)),
        surfaceElevated = parseHexColor(surfaceElevatedHex, Color(0xFF151C2C)),
        primary = parseHexColor(primaryHex, Color(0xFF38BDF8)),
        secondary = parseHexColor(secondaryHex, Color(0xFF7C3AED)),
        accent = parseHexColor(accentHex, Color(0xFF22D3EE)),
        textPrimary = parseHexColor(textPrimaryHex, Color.White),
        textMuted = parseHexColor(textMutedHex, Color(0xFF94A3B8))
    )
}

/**
 * Shared text style mixin for crisp, non-jittering tabular numerals.
 */
val TabularNumStyle: TextStyle = TextStyle(
    fontFeatureSettings = "tnum"
)

val LocalMonarchPalette = staticCompositionLocalOf<MonarchPalette> {
    BuiltInThemes.SHADOW_MONARCH.toMonarchPalette()
}

private fun buildTypography(palette: MonarchPalette): Typography {
    return Typography(
        displayLarge = TextStyle(
            fontFamily = FontFamily.SansSerif,
            fontWeight = FontWeight.Bold,
            fontSize = 48.sp,
            lineHeight = 52.sp,
            letterSpacing = (-1.5).sp,
            color = palette.textPrimary,
            fontFeatureSettings = "tnum"
        ),
        headlineMedium = TextStyle(
            fontFamily = FontFamily.SansSerif,
            fontWeight = FontWeight.Bold,
            fontSize = 24.sp,
            lineHeight = 30.sp,
            letterSpacing = (-0.4).sp,
            color = palette.textPrimary
        ),
        headlineSmall = TextStyle(
            fontFamily = FontFamily.SansSerif,
            fontWeight = FontWeight.SemiBold,
            fontSize = 20.sp,
            lineHeight = 26.sp,
            letterSpacing = (-0.2).sp,
            color = palette.textPrimary
        ),
        titleMedium = TextStyle(
            fontFamily = FontFamily.SansSerif,
            fontWeight = FontWeight.SemiBold,
            fontSize = 16.sp,
            lineHeight = 22.sp,
            color = palette.textPrimary
        ),
        titleSmall = TextStyle(
            fontFamily = FontFamily.SansSerif,
            fontWeight = FontWeight.SemiBold,
            fontSize = 14.sp,
            lineHeight = 20.sp,
            color = palette.textPrimary
        ),
        bodyMedium = TextStyle(
            fontFamily = FontFamily.SansSerif,
            fontWeight = FontWeight.Normal,
            fontSize = 14.sp,
            lineHeight = 20.sp,
            color = palette.textPrimary
        ),
        bodySmall = TextStyle(
            fontFamily = FontFamily.SansSerif,
            fontWeight = FontWeight.Normal,
            fontSize = 12.sp,
            lineHeight = 17.sp,
            color = palette.textMuted
        ),
        labelLarge = TextStyle(
            fontFamily = FontFamily.SansSerif,
            fontWeight = FontWeight.SemiBold,
            fontSize = 14.sp,
            lineHeight = 18.sp,
            letterSpacing = 0.2.sp,
            color = palette.textPrimary
        ),
        labelMedium = TextStyle(
            fontFamily = FontFamily.SansSerif,
            fontWeight = FontWeight.SemiBold,
            fontSize = 12.sp,
            lineHeight = 16.sp,
            letterSpacing = 0.4.sp,
            color = palette.textMuted
        ),
        labelSmall = TextStyle(
            fontFamily = FontFamily.SansSerif,
            fontWeight = FontWeight.Medium,
            fontSize = 10.sp,
            lineHeight = 14.sp,
            letterSpacing = 0.7.sp,
            color = palette.textMuted
        )
    )
}

/**
 * Root OLED Compose theme applying [themeSpec] to both [LocalMonarchPalette] and Material 3.
 */
@Composable
fun MonarchTheme(
    themeSpec: ThemeSpec = BuiltInThemes.SHADOW_MONARCH,
    content: @Composable () -> Unit
) {
    val palette = themeSpec.toMonarchPalette()
    val colorScheme = darkColorScheme(
        primary = palette.primary,
        onPrimary = palette.onPrimary,
        secondary = palette.secondary,
        onSecondary = palette.onSecondary,
        tertiary = palette.accent,
        onTertiary = if (palette.accent.luminance() > 0.42f) Color(0xFF06080E) else Color.White,
        background = palette.bg,
        onBackground = palette.textPrimary,
        surface = palette.surface,
        onSurface = palette.textPrimary,
        surfaceVariant = palette.surfaceElevated,
        onSurfaceVariant = palette.textMuted,
        error = palette.danger,
        onError = Color.White,
        outline = palette.textMuted.copy(alpha = 0.35f),
        outlineVariant = palette.borderSubtle
    )

    CompositionLocalProvider(LocalMonarchPalette provides palette) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = buildTypography(palette),
            content = content
        )
    }
}
