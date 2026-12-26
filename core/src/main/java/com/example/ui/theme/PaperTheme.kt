package com.example.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp
import com.example.R
import kotlin.math.abs
import kotlin.random.Random

/**
 * Paper-collage palette and type.
 *
 * The look: everything sits on a cardboard sheet, and each element is a separate piece of paper
 * glued on top. Big sheets and big numbers are torn, buttons and small boxes are scissor-cut with
 * sharp edges, and the print is a slightly off-register halftone.
 */
object PaperPalette {
    // كل الألوان بقت بتقرا من الپاليت الحالية (نهاري أو ليلي) بدل ما تكون ثابتة.
    val kraft: Color @Composable get() = LocalPaperColors.current.kraft
    val kraftShade: Color @Composable get() = LocalPaperColors.current.kraftShade
    val kraftLight: Color @Composable get() = LocalPaperColors.current.kraftLight

    val paper: Color @Composable get() = LocalPaperColors.current.paper
    val paperWarm: Color @Composable get() = LocalPaperColors.current.paperWarm
    val paperCold: Color @Composable get() = LocalPaperColors.current.paperCold
    val paperEdge: Color @Composable get() = LocalPaperColors.current.paperEdge

    val ink: Color @Composable get() = LocalPaperColors.current.ink
    val inkSoft: Color @Composable get() = LocalPaperColors.current.inkSoft
    val inkFaint: Color @Composable get() = LocalPaperColors.current.inkFaint

    val red: Color @Composable get() = LocalPaperColors.current.red
    val redDeep: Color @Composable get() = LocalPaperColors.current.redDeep
    val teal: Color @Composable get() = LocalPaperColors.current.teal
    val green: Color @Composable get() = LocalPaperColors.current.green
    val mustard: Color @Composable get() = LocalPaperColors.current.mustard
    val graphLine: Color @Composable get() = LocalPaperColors.current.graphLine
    val graphPaper: Color @Composable get() = LocalPaperColors.current.graphPaper

    val darkPaper: Color @Composable get() = LocalPaperColors.current.kraftShade
}

/** Kufam is the display face: heavy, geometric, and used for every headline and big number. */
val KufamFamily = FontFamily(
    Font(R.font.kufam_black, FontWeight.Black),
    Font(R.font.kufam_bold, FontWeight.Bold),
    Font(R.font.kufam_semibold, FontWeight.SemiBold)
)

/** Cairo stays the reading face for long Arabic body copy. */
val CairoFamily = FontFamily(
    Font(R.font.cairo, FontWeight.Normal),
    Font(R.font.cairo, FontWeight.Bold)
)

/** Micro labels: mono, letterspaced, small caps feel. */
val MonoFamily = FontFamily(
    Font(R.font.jetbrains_mono, FontWeight.Normal),
    Font(R.font.jetbrains_mono, FontWeight.Bold)
)

object PaperType {
    val display: TextUnit = 40.sp
    val headline: TextUnit = 30.sp
    val title: TextUnit = 20.sp
    val body: TextUnit = 15.sp
    val label: TextUnit = 12.sp
    val micro: TextUnit = 9.sp
    /** Letter spacing for the mono micro labels (SCORE · THRESH · SETUP 1/3). */
    val microTracking: TextUnit = 1.6.sp
}

/**
 * Deterministic pseudo-random in [-1, 1] for a given seed and index, so a torn edge keeps the same
 * shape across recompositions instead of shimmering.
 */
internal fun jitter(seed: Int, index: Int): Float {
    val x = (seed * 73856093) xor (index * 19349663)
    val h = abs(x % 1000)
    return (h / 500f) - 1f
}
