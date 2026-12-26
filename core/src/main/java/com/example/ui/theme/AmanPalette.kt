package com.example.ui.theme

import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

/**
 * The app's colours, in two real modes.
 *
 * The hues are the ones he picked - kraft, cream, ink, stamp red, stamped green, ochre - but the
 * collage is gone: these are flat surfaces with no torn edges, tape or grain. Dark mode is the same
 * family at night: deep warm brown grounds with cream print, not the light palette dimmed.
 */
data class PaperColors(
    val isDark: Boolean,
    // Grounds
    val kraft: Color,
    val kraftShade: Color,
    val kraftLight: Color,
    // Surfaces
    val paper: Color,
    val paperWarm: Color,
    val paperCold: Color,
    val paperEdge: Color,
    // Print
    val ink: Color,
    val inkSoft: Color,
    val inkFaint: Color,
    // Marks
    val red: Color,
    val redDeep: Color,
    val teal: Color,
    val green: Color,
    val mustard: Color,
    val graphLine: Color,
    val graphPaper: Color,
    val shadow: Color
)

val LightPaperColors = PaperColors(
    isDark = false,
    kraft = Color(0xFFC4A57B),
    kraftShade = Color(0xFFB0926A),
    kraftLight = Color(0xFFD3B992),
    paper = Color(0xFFF6EEDD),
    paperWarm = Color(0xFFF2E7D3),
    paperCold = Color(0xFFEDE6D8),
    paperEdge = Color(0xFFDCCFB4),
    ink = Color(0xFF2A1E12),
    inkSoft = Color(0xFF5C4C3A),
    inkFaint = Color(0xFF6F6657),
    red = Color(0xFFB23A2E),
    redDeep = Color(0xFF8E2A1E),
    teal = Color(0xFF2A6C74),
    green = Color(0xFF3F6B45),
    mustard = Color(0xFFB8791F),
    graphLine = Color(0xFF9DB4C6),
    graphPaper = Color(0xFFFBF6E9),
    shadow = Color(0x332A1E12)
)

val DarkPaperColors = PaperColors(
    isDark = true,
    kraft = Color(0xFF1C1712),
    kraftShade = Color(0xFF14100C),
    kraftLight = Color(0xFF26201A),
    paper = Color(0xFF2A231B),
    paperWarm = Color(0xFF322A21),
    paperCold = Color(0xFF251F18),
    paperEdge = Color(0xFF443A2E),
    ink = Color(0xFFF4EADB),
    inkSoft = Color(0xFFCDBFA9),
    inkFaint = Color(0xFF9A8C79),
    red = Color(0xFFE0705F),
    redDeep = Color(0xFFB23A2E),
    teal = Color(0xFF6FA6AE),
    green = Color(0xFF87AE8B),
    mustard = Color(0xFFD9B24C),
    graphLine = Color(0xFF4A6172),
    graphPaper = Color(0xFF231D16),
    shadow = Color(0x66000000)
)

val LocalPaperColors = staticCompositionLocalOf { LightPaperColors }
