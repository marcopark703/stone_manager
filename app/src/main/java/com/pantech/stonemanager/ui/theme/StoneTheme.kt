package com.pantech.stonemanager.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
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

/**
 * Warm hanji / Muji paper palette, ported 1:1 from the final STONE Manager web app
 * (`novabossa/stone/index.html`, v1.5).
 *
 * One paper theme only: the web app dropped dark mode when it moved to the paper look, so the
 * palette no longer switches with the system. The legacy token names (`canvas`, `card`,
 * `textPrimary`, `accentBlue`, …) stay as aliases so the connection sheet and the remaining
 * components keep compiling against the paper tones.
 */
@Immutable
data class StonePalette(
    /** Page background — warm hanji paper. */
    val paper: Color,
    /** One tone darker than the paper: slider rail, pressed fills. */
    val paper2: Color,
    /** Card surface. */
    val card: Color,
    /** Subtle surface inside a card (info tiles, unselected chips). */
    val subtle: Color,
    /** Hairline border. */
    val border: Color,
    /** Ink text. */
    val ink: Color,
    /** Muted text. */
    val muted: Color,
    /** Faintest text (disabled / placeholder). */
    val faint: Color,
    /** Sage accent. */
    val sage: Color,
    val sageTrack: Color,
    val sageTrackDeep: Color,
    val sageSoft: Color,
    /** Deep sage text on sage tints. */
    val deepSage: Color,
    /** Brass knob accent. */
    val brass: Color,
    val brassDeep: Color,
    val ok: Color,
    val warn: Color,
    val bad: Color
) {
    // ---- Legacy aliases (paper tones) ----
    val isDark: Boolean get() = false
    val canvas: Color get() = paper
    val cardElevated: Color get() = card
    val fillSecondary: Color get() = subtle
    val fillTertiary: Color get() = paper2
    val divider: Color get() = border
    val textPrimary: Color get() = ink
    val textSecondary: Color get() = muted
    val textTertiary: Color get() = faint
    val accentBlue: Color get() = sage
    val accentGreen: Color get() = ok
    val accentAmber: Color get() = brass
    val accentRed: Color get() = bad
    val segmentTrack: Color get() = subtle
    val segmentThumb: Color get() = card
}

val PaperStonePalette = StonePalette(
    paper = Color(0xFFF5F1E8),
    paper2 = Color(0xFFEAE4D6),
    card = Color(0xFFFAF7F0),
    subtle = Color(0xFFEFEAE0),
    border = Color(0xFFE3DCCD),
    ink = Color(0xFF26211C),
    muted = Color(0xFF6E655A),
    faint = Color(0xFF9C9386),
    sage = Color(0xFF7A8A72),
    sageTrack = Color(0xFFBDC8B7),
    sageTrackDeep = Color(0xFF9CB094),
    sageSoft = Color(0x297A8A72),
    deepSage = Color(0xFF35412C),
    brass = Color(0xFFB99452),
    brassDeep = Color(0xFF8C6B32),
    ok = Color(0xFF5B7A5E),
    warn = Color(0xFFB87333),
    bad = Color(0xFFA94B43)
)

val LocalStonePalette = staticCompositionLocalOf { PaperStonePalette }

private val StoneTypography = Typography(
    headlineMedium = TextStyle(
        fontSize = 28.sp,
        lineHeight = 34.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = (-0.6).sp
    ),
    titleLarge = TextStyle(
        fontSize = 22.sp,
        lineHeight = 28.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = (-0.4).sp
    ),
    titleMedium = TextStyle(
        fontSize = 17.sp,
        lineHeight = 22.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = (-0.3).sp
    ),
    titleSmall = TextStyle(
        fontSize = 15.sp,
        lineHeight = 20.sp,
        fontWeight = FontWeight.Medium,
        letterSpacing = (-0.2).sp
    ),
    bodyLarge = TextStyle(
        fontSize = 16.sp,
        lineHeight = 22.sp,
        fontWeight = FontWeight.Normal,
        letterSpacing = (-0.2).sp
    ),
    bodyMedium = TextStyle(
        fontSize = 14.sp,
        lineHeight = 19.sp,
        fontWeight = FontWeight.Normal,
        letterSpacing = (-0.1).sp
    ),
    bodySmall = TextStyle(
        fontSize = 13.sp,
        lineHeight = 18.sp,
        fontWeight = FontWeight.Normal
    ),
    labelLarge = TextStyle(
        fontSize = 13.sp,
        lineHeight = 17.sp,
        fontWeight = FontWeight.Medium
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

/**
 * The paper theme. [themePreference] is kept in the signature for the saved setting and older
 * call sites, but the paper palette is the only theme now.
 */
@Composable
fun StoneTheme(
    themePreference: ThemePreference = ThemePreference.LIGHT,
    content: @Composable () -> Unit
) {
    val palette = PaperStonePalette
    val colorScheme = lightColorScheme(
        primary = palette.sage,
        onPrimary = palette.paper,
        secondary = palette.brass,
        onSecondary = palette.paper,
        background = palette.paper,
        onBackground = palette.ink,
        surface = palette.card,
        onSurface = palette.ink,
        surfaceVariant = palette.subtle,
        onSurfaceVariant = palette.muted,
        outline = palette.border,
        error = palette.bad,
        onError = palette.paper
    )

    CompositionLocalProvider(LocalStonePalette provides palette) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = StoneTypography,
            content = content
        )
    }
}
