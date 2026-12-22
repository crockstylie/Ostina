package fr.antoinehory.ostina.ui.theme

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat

/** Palette identitaire Ostina : Obsidienne & Limetine. */
object OstinaColors {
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

private val OstinaDarkColorScheme = darkColorScheme(
    primary = OstinaColors.Limetine,
    onPrimary = OstinaColors.Obsidian,
    primaryContainer = Color(0xFF2A3608),
    onPrimaryContainer = OstinaColors.Limetine,
    secondary = Color(0xFF9AA5B4),
    onSecondary = OstinaColors.Obsidian,
    background = OstinaColors.Obsidian,
    onBackground = Color(0xFFF0F2F5),
    surface = OstinaColors.SurfaceDark,
    onSurface = Color(0xFFF0F2F5),
    surfaceVariant = OstinaColors.SurfaceVariantDark,
    onSurfaceVariant = Color(0xFF9CA6B5),
    outline = OstinaColors.OutlineDark
)

private val OstinaLightColorScheme = lightColorScheme(
    primary = OstinaColors.LimetineTextOnLight,
    onPrimary = Color.White,
    primaryContainer = OstinaColors.Limetine,
    onPrimaryContainer = OstinaColors.Obsidian,
    secondary = Color(0xFF4E5663),
    onSecondary = Color.White,
    background = OstinaColors.PaperLight,
    onBackground = OstinaColors.InkLight,
    surface = OstinaColors.SurfaceLight,
    onSurface = OstinaColors.InkLight,
    surfaceVariant = Color(0xFFEBEDE8),
    onSurfaceVariant = Color(0xFF4E5663),
    outline = Color(0xFFD4D8CE)
)

/** Typographie Ostina (avec support des chiffres tabulaires `tnum` pour BPM et mesures). */
val OstinaTypography = Typography(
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
fun OstinaTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) OstinaDarkColorScheme else OstinaLightColorScheme
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window ?: return@SideEffect
            val controller = WindowCompat.getInsetsController(window, view)
            controller.isAppearanceLightStatusBars = !darkTheme
            controller.isAppearanceLightNavigationBars = !darkTheme
        }
    }
    MaterialTheme(
        colorScheme = colorScheme,
        typography = OstinaTypography,
        content = content
    )
}
