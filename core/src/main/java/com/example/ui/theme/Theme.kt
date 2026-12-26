package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import com.example.model.AppLanguage
import com.example.model.ThemeMode
import com.example.ui.i18n.LocalAppLanguage

/**
 * The colour slots every screen already reads. The names come from the old glass theme; the values
 * are now the paper-collage palette, so screens that only use these slots re-skinned without edits.
 */
data class LiquidGlassColors(
    val isDark: Boolean,
    val glassFill: Color,
    val glassFillStrong: Color,
    val glassHighlightTop: Color,
    val glassHighlightBottom: Color,
    val glassShadow: Color,
    val subtleText: Color,
    val safe: Color,
    val suspicious: Color,
    val danger: Color,
    val listening: Color
)

private fun glassFor(p: PaperColors) = LiquidGlassColors(
    isDark = p.isDark,
    glassFill = p.paper,
    glassFillStrong = p.paperWarm,
    glassHighlightTop = if (p.isDark) Color(0x14FFFFFF) else Color(0x33FFFFFF),
    glassHighlightBottom = if (p.isDark) Color(0x22000000) else Color(0x11000000),
    glassShadow = p.shadow,
    subtleText = p.inkFaint,
    safe = p.green,
    suspicious = p.mustard,
    danger = p.red,
    listening = p.teal
)

val LocalLiquidGlass = staticCompositionLocalOf { glassFor(LightPaperColors) }

/** نهاري: كرتون كرافت + ورق كريمي + حبر غامق. */
private fun lightScheme(p: PaperColors) = lightColorScheme(
    primary = p.red, onPrimary = p.paper,
    primaryContainer = p.paperWarm, onPrimaryContainer = p.ink,
    secondary = p.green, onSecondary = p.paper,
    secondaryContainer = p.paperWarm, onSecondaryContainer = p.ink,
    tertiary = p.teal, onTertiary = p.paper,
    error = p.red, onError = p.paper,
    background = p.kraft, onBackground = p.ink,
    surface = p.paper, onSurface = p.ink,
    surfaceVariant = p.paperWarm, onSurfaceVariant = p.inkSoft,
    outline = p.paperEdge
)

/** ليلي: نفس العيلة على أرضية بني غامق وحبر كريمي. */
private fun darkScheme(p: PaperColors) = darkColorScheme(
    primary = p.red, onPrimary = p.kraft,
    primaryContainer = p.paperWarm, onPrimaryContainer = p.ink,
    secondary = p.green, onSecondary = p.kraft,
    secondaryContainer = p.paperWarm, onSecondaryContainer = p.ink,
    tertiary = p.teal, onTertiary = p.kraft,
    error = p.red, onError = p.kraft,
    background = p.kraft, onBackground = p.ink,
    surface = p.paper, onSurface = p.ink,
    surfaceVariant = p.paperWarm, onSurfaceVariant = p.inkSoft,
    outline = p.paperEdge
)


@Composable
fun AmanTheme(
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    language: AppLanguage = AppLanguage.AR,
    content: @Composable () -> Unit
) {
    val isDark = when (themeMode) {
        ThemeMode.DARK -> true
        ThemeMode.LIGHT -> false
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
    }
    // الپاليت نفسها بتتغير مع الوضع، فكل شاشة بتاخد ألوانها من هنا.
    val palette = if (isDark) DarkPaperColors else LightPaperColors
    val colorScheme = if (isDark) darkScheme(palette) else lightScheme(palette)
    val glass = glassFor(palette)

    val direction = if (language == AppLanguage.AR) LayoutDirection.Rtl else LayoutDirection.Ltr

    CompositionLocalProvider(
        LocalAppLanguage provides language,
        LocalLayoutDirection provides direction,
        LocalLiquidGlass provides glass,
        LocalPaperColors provides palette
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            shapes = AmanShapes,
            typography = amanTypography(language == AppLanguage.AR),
            content = content
        )
    }
}
