package com.pantech.stonemanager.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.pantech.stonemanager.data.ThemePreference

@Immutable
data class StonePalette(
    val isDark: Boolean,
    val canvas: Color,
    val cardGlass: Color,
    val cardGlassElevated: Color,
    val hairlineBorder: Color,
    val divider: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textTertiary: Color,
    val accentBlue: Color,
    val accentGreen: Color,
    val accentAmber: Color,
    val accentRed: Color,
    val sliderTrack: Color
)

val DarkStonePalette = StonePalette(
    isDark = true,
    canvas = Color(0xFF0B0C10),
    cardGlass = Color(0xCC171920),
    cardGlassElevated = Color(0xE61F222B),
    hairlineBorder = Color(0x1FFFFFFF),
    divider = Color(0x14FFFFFF),
    textPrimary = Color(0xFFF5F5F7),
    textSecondary = Color(0xFFA1A4AE),
    textTertiary = Color(0xFF6E717B),
    accentBlue = Color(0xFF0A84FF),
    accentGreen = Color(0xFF30D158),
    accentAmber = Color(0xFFFF9F0A),
    accentRed = Color(0xFFFF453A),
    sliderTrack = Color(0x26FFFFFF)
)

val LightStonePalette = StonePalette(
    isDark = false,
    canvas = Color(0xFFF2F2F7),
    cardGlass = Color(0xD9FFFFFF),
    cardGlassElevated = Color(0xF2FFFFFF),
    hairlineBorder = Color(0x1A000000),
    divider = Color(0x14000000),
    textPrimary = Color(0xFF1C1C1E),
    textSecondary = Color(0xFF636366),
    textTertiary = Color(0xFF8E8E93),
    accentBlue = Color(0xFF007AFF),
    accentGreen = Color(0xFF34C759),
    accentAmber = Color(0xFFFF9500),
    accentRed = Color(0xFFFF3B30),
    sliderTrack = Color(0x1A000000)
)

val LocalStonePalette = staticCompositionLocalOf { DarkStonePalette }

private val StoneTypography = Typography(
    headlineMedium = TextStyle(
        fontSize = 26.sp,
        lineHeight = 32.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = (-0.5).sp
    ),
    titleLarge = TextStyle(
        fontSize = 20.sp,
        lineHeight = 26.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = (-0.3).sp
    ),
    titleMedium = TextStyle(
        fontSize = 16.sp,
        lineHeight = 22.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = (-0.2).sp
    ),
    bodyLarge = TextStyle(
        fontSize = 15.sp,
        lineHeight = 21.sp,
        fontWeight = FontWeight.Normal
    ),
    bodyMedium = TextStyle(
        fontSize = 13.sp,
        lineHeight = 18.sp,
        fontWeight = FontWeight.Normal
    ),
    labelMedium = TextStyle(
        fontSize = 12.sp,
        lineHeight = 16.sp,
        fontWeight = FontWeight.Medium
    ),
    labelSmall = TextStyle(
        fontSize = 11.sp,
        lineHeight = 14.sp,
        fontWeight = FontWeight.Medium
    )
)

@Composable
fun StoneTheme(
    themePreference: ThemePreference = ThemePreference.DARK,
    content: @Composable () -> Unit
) {
    val useDark = when (themePreference) {
        ThemePreference.DARK -> true
        ThemePreference.LIGHT -> false
        ThemePreference.SYSTEM -> isSystemInDarkTheme()
    }
    val palette = if (useDark) DarkStonePalette else LightStonePalette
    val colorScheme = if (useDark) {
        darkColorScheme(
            primary = palette.accentBlue,
            background = palette.canvas,
            surface = palette.cardGlass,
            surfaceVariant = palette.cardGlassElevated,
            onBackground = palette.textPrimary,
            onSurface = palette.textPrimary,
            onSurfaceVariant = palette.textSecondary,
            error = palette.accentRed
        )
    } else {
        lightColorScheme(
            primary = palette.accentBlue,
            background = palette.canvas,
            surface = palette.cardGlass,
            surfaceVariant = palette.cardGlassElevated,
            onBackground = palette.textPrimary,
            onSurface = palette.textPrimary,
            onSurfaceVariant = palette.textSecondary,
            error = palette.accentRed
        )
    }

    CompositionLocalProvider(LocalStonePalette provides palette) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = StoneTypography,
            content = content
        )
    }
}
