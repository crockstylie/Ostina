package fr.antoinehory.ostinati.ui.theme

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import fr.antoinehory.ostinati.domain.theme.AccentContrast

/** Palette identitaire Ostinati : Obsidienne & Limetine. */
object OstinatiColors {
    val Obsidian = Color(0xFF0B0D10)
    val SurfaceDark = Color(0xFF141820)
    val SurfaceVariantDark = Color(0xFF1B212C)
    val OutlineDark = Color(0xFF222834)
    val Limetine = Color(0xFFB4E619)
    val LimetineTextOnLight = Color(0xFF4D6600)
    val PaperLight = Color(0xFFF6F7F4)
    val SurfaceLight = Color(0xFFFFFFFF)
    val InkLight = Color(0xFF111317)
    val SheetPaper = Color(0xFFFAFBF8)
    val SheetNight = Obsidian
    val WarningAmber = Color(0xFFF5A623)
}

/** Palette dynamique d'accent Ostinati (Lot 9.5, contraste WCAG calculé). */
@Immutable
data class OstinatiAccentPalette(
    val accentArgb: Int = AccentContrast.DEFAULT_LIMETINE_ARGB,
    val accent: Color = OstinatiColors.Limetine,
    val onAccent: Color = OstinatiColors.Obsidian,
    val accentTextOnLight: Color = OstinatiColors.LimetineTextOnLight,
    val containerDark: Color = Color(0xFF2A3608)
)

val LocalOstinatiAccent = staticCompositionLocalOf { OstinatiAccentPalette() }

object OstinatiTheme {
    val accent: Color
        @Composable @ReadOnlyComposable get() = LocalOstinatiAccent.current.accent
    val onAccent: Color
        @Composable @ReadOnlyComposable get() = LocalOstinatiAccent.current.onAccent
    val accentTextOnLight: Color
        @Composable @ReadOnlyComposable get() = LocalOstinatiAccent.current.accentTextOnLight
    val accentArgb: Int
        @Composable @ReadOnlyComposable get() = LocalOstinatiAccent.current.accentArgb
    val accentPalette: OstinatiAccentPalette
        @Composable @ReadOnlyComposable get() = LocalOstinatiAccent.current
}

private fun buildDarkColorScheme(palette: OstinatiAccentPalette) = darkColorScheme(
    primary = palette.accent,
    onPrimary = palette.onAccent,
    primaryContainer = palette.containerDark,
    onPrimaryContainer = palette.accent,
    secondary = Color(0xFF9AA5B4),
    onSecondary = OstinatiColors.Obsidian,
    background = OstinatiColors.Obsidian,
    onBackground = Color(0xFFF0F2F5),
    surface = OstinatiColors.SurfaceDark,
    onSurface = Color(0xFFF0F2F5),
    surfaceVariant = OstinatiColors.SurfaceVariantDark,
    onSurfaceVariant = Color(0xFF9CA6B5),
    outline = OstinatiColors.OutlineDark
)

private fun buildLightColorScheme(palette: OstinatiAccentPalette) = lightColorScheme(
    primary = palette.accentTextOnLight,
    onPrimary = Color.White,
    primaryContainer = palette.accent,
    onPrimaryContainer = palette.onAccent,
    secondary = Color(0xFF4E5663),
    onSecondary = Color.White,
    background = OstinatiColors.PaperLight,
    onBackground = OstinatiColors.InkLight,
    surface = OstinatiColors.SurfaceLight,
    onSurface = OstinatiColors.InkLight,
    surfaceVariant = Color(0xFFEBEDE8),
    onSurfaceVariant = Color(0xFF4E5663),
    outline = Color(0xFFD4D8CE)
)

/** Typographie Ostinati (avec support des chiffres tabulaires `tnum` pour BPM et mesures). */
val OstinatiTypography = Typography(
    titleLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 20.sp,
        lineHeight = 26.sp
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 16.sp,
        lineHeight = 22.sp
    ),
    bodyMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 20.sp
    ),
    labelMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        lineHeight = 16.sp,
        fontFeatureSettings = "tnum"
    )
)

@Composable
fun OstinatiTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    accentColorArgb: Int = AccentContrast.DEFAULT_LIMETINE_ARGB,
    content: @Composable () -> Unit
) {
    val accentPalette = remember(accentColorArgb) {
        val opaque = accentColorArgb or (0xFF shl 24)
        OstinatiAccentPalette(
            accentArgb = opaque,
            accent = Color(opaque),
            onAccent = Color(AccentContrast.bestOnAccentArgb(opaque)),
            accentTextOnLight = Color(AccentContrast.accentTextOnLightArgb(opaque)),
            containerDark = Color(AccentContrast.containerDarkArgb(opaque))
        )
    }
    val colorScheme = remember(darkTheme, accentPalette) {
        if (darkTheme) buildDarkColorScheme(accentPalette) else buildLightColorScheme(accentPalette)
    }
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window ?: return@SideEffect
            val controller = WindowCompat.getInsetsController(window, view)
            controller.isAppearanceLightStatusBars = !darkTheme
            controller.isAppearanceLightNavigationBars = !darkTheme
        }
    }
    CompositionLocalProvider(LocalOstinatiAccent provides accentPalette) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = OstinatiTypography,
            content = content
        )
    }
}
