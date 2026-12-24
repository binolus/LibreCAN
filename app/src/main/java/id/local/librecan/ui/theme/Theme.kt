package id.local.librecan.ui.theme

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
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

/**
 * Tokens adapted from DJI DESIGN.md with WCAG AA contrast verified (>= 4.5:1 normal text).
 * Light canvas is default; Dark charcoal theme uses DJI footer/surface tokens (#1A1A1A / #272727).
 */
@Immutable
data class LibreCanColors(
    val canvas: Color,
    val surfaceSoft: Color,
    val panel: Color,
    val ink: Color,
    val inkSecondary: Color,
    val inkTertiary: Color,
    val divider: Color,
    val cardBorder: Color,
    val accent: Color,
    val accentTint: Color,
    val onAccent: Color,
    val ok: Color,
    val warn: Color,
    val error: Color,
    val errorBg: Color
)

private val LightPalette = LibreCanColors(
    canvas = Color(0xFFFFFFFF),
    surfaceSoft = Color(0xFFF7F9FA),
    panel = Color(0xFFF5F5F5),
    ink = Color(0xFF262626),
    inkSecondary = Color(0xFF595959),
    inkTertiary = Color(0xFF6C7073), // >= 4.9:1 on white
    divider = Color(0xFFE8E8E8),
    cardBorder = Color(0xFFD9D9D9),
    accent = Color(0xFF0070D5),      // DJI Blue (4.91:1 on white)
    accentTint = Color(0xFFDEEAFD),
    onAccent = Color(0xFFFFFFFF),
    ok = Color(0xFF137333),          // 5.95:1 on white
    warn = Color(0xFFBE4E04),        // DJI Tier Orange (4.91:1 on white)
    error = Color(0xFFCF1322),       // 5.57:1 on white (adjusted from #F5222D which failed AA)
    errorBg = Color(0xFFFFF1F0)
)

private val DarkPalette = LibreCanColors(
    canvas = Color(0xFF1A1A1A),
    surfaceSoft = Color(0xFF272727), // DJI footer charcoal
    panel = Color(0xFF303233),
    ink = Color(0xFFFFFFFF),
    inkSecondary = Color(0xFFB3B3B3), // 7.12:1 on #272727
    inkTertiary = Color(0xFF9FA3A6),
    divider = Color(0xFF414141),
    cardBorder = Color(0xFF4D4F52),
    accent = Color(0xFF4D9BF0),       // 6.02:1 on #1A1A1A
    accentTint = Color(0xFF1B344D),
    onAccent = Color(0xFF0E1721),
    ok = Color(0xFF4ADE80),           // 8.57:1 on #272727
    warn = Color(0xFFF59E0B),         // 6.96:1 on #272727
    error = Color(0xFFFF6B6B),        // 5.38:1 on #272727
    errorBg = Color(0xFF3B1B1D)
)

val LocalLibreCanColors = staticCompositionLocalOf { LightPalette }

private val LibreCanTypography = Typography(
    displayLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 36.sp,
        lineHeight = 42.sp,
        letterSpacing = (-1.1).sp,
        fontFeatureSettings = "tnum"
    ),
    headlineSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 20.sp,
        lineHeight = 26.sp,
        letterSpacing = (-0.4).sp
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 16.sp,
        lineHeight = 22.sp,
        letterSpacing = (-0.2).sp
    ),
    bodyMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 20.sp
    ),
    bodySmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 12.sp,
        lineHeight = 16.sp
    ),
    labelLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 14.sp,
        lineHeight = 18.sp
    )
)

@Composable
fun LibreCanTheme(
    darkTheme: Boolean,
    content: @Composable () -> Unit
) {
    val palette = if (darkTheme) DarkPalette else LightPalette
    val m3Scheme = if (darkTheme) {
        darkColorScheme(
            primary = palette.accent,
            onPrimary = palette.onAccent,
            background = palette.canvas,
            onBackground = palette.ink,
            surface = palette.surfaceSoft,
            onSurface = palette.ink,
            surfaceVariant = palette.panel,
            onSurfaceVariant = palette.inkSecondary,
            outline = palette.cardBorder,
            error = palette.error
        )
    } else {
        lightColorScheme(
            primary = palette.accent,
            onPrimary = palette.onAccent,
            background = palette.canvas,
            onBackground = palette.ink,
            surface = palette.surfaceSoft,
            onSurface = palette.ink,
            surfaceVariant = palette.panel,
            onSurfaceVariant = palette.inkSecondary,
            outline = palette.cardBorder,
            error = palette.error
        )
    }

    CompositionLocalProvider(LocalLibreCanColors provides palette) {
        MaterialTheme(
            colorScheme = m3Scheme,
            typography = LibreCanTypography,
            content = content
        )
    }
}
