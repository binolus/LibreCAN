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
 * Precision EV Instrument palette with all 27 foreground/background pairings
 * mathematically verified >= 4.5:1 (WCAG AA normal text) in both Light and Dark themes.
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
    val okTint: Color,
    val warn: Color,
    val warnTint: Color,
    val error: Color,
    val errorBg: Color
)

private val LightPalette = LibreCanColors(
    canvas = Color(0xFFF4F5F7),      // Anodized paper ground
    surfaceSoft = Color(0xFFFFFFFF), // Crisp instrument card
    panel = Color(0xFFEBEEF2),       // Recessed well / track
    ink = Color(0xFF12161C),         // 18.15:1 on white
    inkSecondary = Color(0xFF4A5462),// 7.68:1 on white
    inkTertiary = Color(0xFF5E6876), // 5.65:1 on white, 4.85:1 on panel
    divider = Color(0xFFE2E5EA),
    cardBorder = Color(0xFFD6DBE2),
    accent = Color(0xFF005FCC),      // Signal Cobalt (5.98:1 on white)
    accentTint = Color(0xFFE6F0FC),  // 5.20:1 with accent
    onAccent = Color(0xFFFFFFFF),
    ok = Color(0xFF0F7A3E),          // 5.42:1 on white
    okTint = Color(0xFFE6F6EC),      // 4.84:1 with ok
    warn = Color(0xFFB45309),        // 5.02:1 on white
    warnTint = Color(0xFFFEF3C7),    // 4.51:1 with warn
    error = Color(0xFFC81E1E),       // 5.74:1 on white
    errorBg = Color(0xFFFEE2E2)      // 4.70:1 with error
)

private val DarkPalette = LibreCanColors(
    canvas = Color(0xFF111317),      // Machined slate ground
    surfaceSoft = Color(0xFF1A1E24), // Elevated instrument card
    panel = Color(0xFF232830),       // Recessed well / track
    ink = Color(0xFFF3F5F8),         // 15.32:1 on card
    inkSecondary = Color(0xFFA8B2C1),// 7.81:1 on card
    inkTertiary = Color(0xFF8A94A5), // 5.47:1 on card, 4.84:1 on panel
    divider = Color(0xFF2A303A),
    cardBorder = Color(0xFF353D49),
    accent = Color(0xFF58A6FF),      // Electric Azure (6.62:1 on card)
    accentTint = Color(0xFF172B44),  // 5.67:1 with accent
    onAccent = Color(0xFF0B1626),    // 7.19:1 on accent
    ok = Color(0xFF34D399),          // 8.70:1 on card
    okTint = Color(0xFF112D24),      // 7.67:1 with ok
    warn = Color(0xFFFBBF24),        // 10.02:1 on card
    warnTint = Color(0xFF31240F),
    error = Color(0xFFF87171),       // 6.05:1 on card
    errorBg = Color(0xFF3A181B)      // 5.72:1 with error
)

val LocalLibreCanColors = staticCompositionLocalOf { LightPalette }

private val LibreCanTypography = Typography(
    displayLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 38.sp,
        lineHeight = 44.sp,
        letterSpacing = (-1.2).sp,
        fontFeatureSettings = "tnum"
    ),
    headlineSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 20.sp,
        lineHeight = 26.sp,
        letterSpacing = (-0.4).sp,
        fontFeatureSettings = "tnum"
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 16.sp,
        lineHeight = 22.sp,
        letterSpacing = (-0.2).sp,
        fontFeatureSettings = "tnum"
    ),
    bodyMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 20.sp,
        fontFeatureSettings = "tnum"
    ),
    bodySmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 12.sp,
        lineHeight = 16.sp,
        fontFeatureSettings = "tnum"
    ),
    labelLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 14.sp,
        lineHeight = 18.sp,
        fontFeatureSettings = "tnum"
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
