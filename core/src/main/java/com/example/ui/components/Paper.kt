package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.AppLanguage
import com.example.ui.i18n.LocalAppLanguage
import com.example.ui.i18n.tr
import com.example.ui.theme.KufamFamily
import com.example.ui.theme.MonoFamily
import com.example.ui.theme.PaperPalette
import com.example.ui.theme.PaperType
import com.example.ui.theme.jitter

// ---------------------------------------------------------------------------------------------
// Shapes: torn paper (big sheets, big numbers) and scissor-cut (buttons, small boxes)
// ---------------------------------------------------------------------------------------------

/** A sheet with a ragged, hand-torn edge. Deterministic per [seed]. */
class TornPaperShape(
    private val seed: Int = 7,
    private val amplitude: Dp = 4.dp,
    private val segment: Dp = 22.dp
) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        // الكولاج الورقي اتشال: الحواف بقت ناعمة ومن غير تمزّق.
        return RoundedCornerShape(22.dp).createOutline(size, layoutDirection, density)
    }

    private fun tornOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val amp = with(density) { amplitude.toPx() }
        val seg = with(density) { segment.toPx() }.coerceAtLeast(6f)
        val path = Path()
        var index = 0

        // top: left -> right
        path.moveTo(0f, 0f + jitter(seed, index++) * amp * 0.4f)
        var x = 0f
        while (x < size.width) {
            x = (x + seg).coerceAtMost(size.width)
            path.lineTo(x, jitter(seed, index++) * amp * 0.6f)
        }
        // right: top -> bottom
        var y = 0f
        while (y < size.height) {
            y = (y + seg).coerceAtMost(size.height)
            path.lineTo(size.width + jitter(seed, index++) * amp * 0.5f, y)
        }
        // bottom: right -> left
        x = size.width
        while (x > 0f) {
            x = (x - seg).coerceAtLeast(0f)
            path.lineTo(x, size.height + jitter(seed, index++) * amp * 0.6f)
        }
        // left: bottom -> top
        y = size.height
        while (y > 0f) {
            y = (y - seg).coerceAtLeast(0f)
            path.lineTo(0f + jitter(seed, index++) * amp * 0.5f, y)
        }
        path.close()
        return Outline.Generic(path)
    }
}

/** A piece cut with scissors: straight edges with tiny notches and a hair of skew. */
class ScissorCutShape(
    private val seed: Int = 3,
    private val notch: Dp = 1.5.dp
) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        return RoundedCornerShape(14.dp).createOutline(size, layoutDirection, density)
    }

    private fun cutOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val n = with(density) { notch.toPx() }
        val path = Path()
        path.moveTo(0f, jitter(seed, 1) * n)
        path.lineTo(size.width * 0.5f, jitter(seed, 2) * n * 0.6f)
        path.lineTo(size.width, jitter(seed, 3) * n)
        path.lineTo(size.width + jitter(seed, 4) * n * 0.6f, size.height * 0.5f)
        path.lineTo(size.width, size.height + jitter(seed, 5) * n)
        path.lineTo(size.width * 0.4f, size.height + jitter(seed, 6) * n * 0.6f)
        path.lineTo(0f, size.height + jitter(seed, 7) * n)
        path.lineTo(jitter(seed, 8) * n * 0.6f, size.height * 0.5f)
        path.close()
        return Outline.Generic(path)
    }
}

// ---------------------------------------------------------------------------------------------
// Background: the cardboard sheet everything is glued onto
// ---------------------------------------------------------------------------------------------

@Composable
fun PaperBackground(modifier: Modifier = Modifier, content: @Composable BoxScope.() -> Unit) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(PaperPalette.kraft)
    ) {
        content()
    }
}

// ---------------------------------------------------------------------------------------------
// Paper surfaces
// ---------------------------------------------------------------------------------------------

/**
 * A piece of paper glued onto the board. Torn by default (big sheets), scissor-cut for small ones.
 * [accentTint] colours a thin printed rule along the top edge, as the mockups do for state.
 */
@Composable
fun PaperCard(
    modifier: Modifier = Modifier,
    torn: Boolean = true,
    seed: Int = 7,
    rotation: Float = 0f,
    accentTint: Color? = null,
    dotGrid: Boolean = false,
    shadow: Dp = 6.dp,
    contentPadding: Dp = 16.dp,
    content: @Composable ColumnScope.() -> Unit
) {
    val shape = RoundedCornerShape(22.dp)
    Box(
        modifier = modifier
            .shadow(shadow, shape, clip = false, ambientColor = PaperPalette.ink, spotColor = PaperPalette.ink)
            .background(PaperPalette.paper, shape)
            .then(
                if (accentTint != null) {
                    Modifier.drawBehind {
                        drawRect(
                            color = accentTint.copy(alpha = 0.85f),
                            topLeft = Offset(0f, 0f),
                            size = Size(size.width, 3.dp.toPx())
                        )
                    }
                } else Modifier
            )
    ) {
        Column(modifier = Modifier.padding(contentPadding), content = content)
    }
}

/** Small scissor-cut box used for chips, buttons and stamps of paper. */
@Composable
fun PaperPill(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    accentTint: Color? = null,
    seed: Int = 11,
    filled: Boolean = false,
    content: @Composable RowScope.() -> Unit
) {
    val shape = RoundedCornerShape(50)
    val bg = when {
        accentTint != null && filled -> accentTint
        accentTint != null -> accentTint.copy(alpha = 0.14f)
        else -> PaperPalette.paperWarm
    }
    Row(
        modifier = modifier
            .shadow(3.dp, shape, clip = false, ambientColor = PaperPalette.ink, spotColor = PaperPalette.ink)
            .background(bg, shape)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
        content = content
    )
}

// ---------------------------------------------------------------------------------------------
// Marks: stamps, tape, micro labels, highlight
// ---------------------------------------------------------------------------------------------

/** A rubber stamp: outlined box with heavy Arabic inside, slightly rotated, ink pressed unevenly. */
@Composable
fun RubberStamp(
    text: String,
    modifier: Modifier = Modifier,
    color: Color = PaperPalette.red,
    rotation: Float = 0f,
    textSize: Int = 13
) {
    Box(
        modifier = modifier
            .rotate(rotation)
            .border(2.dp, color.copy(alpha = 0.85f), MaterialTheme.shapes.extraSmall)
            .padding(horizontal = 10.dp, vertical = 4.dp)
    ) {
        Text(
            text = text,
            fontFamily = KufamFamily,
            fontWeight = FontWeight.Black,
            fontSize = textSize.sp,
            color = color.copy(alpha = 0.9f)
        )
    }
}

/** A strip of masking tape holding a card down. */
@Composable
fun TapeStrip(
    modifier: Modifier = Modifier,
    width: Dp = 74.dp,
    rotation: Float = -3f
) {
    // الشريط اللاصق اتشال مع الكولاج؛ العنصر باقي عشان الشاشات القديمة تفضل تشتغل.
    Spacer(modifier = modifier.size(width = width, height = 0.dp))
}

/** Letterspaced mono label: SCORE · THRESH · WHY · 3 CUES. */
@Composable
fun MicroLabel(
    text: String,
    modifier: Modifier = Modifier,
    color: Color = PaperPalette.inkFaint,
    align: TextAlign? = null
) {
    Text(
        text = text,
        modifier = modifier,
        fontFamily = MonoFamily,
        fontSize = PaperType.micro,
        letterSpacing = PaperType.microTracking,
        color = color,
        textAlign = align,
        maxLines = 1
    )
}

/** Marker highlight behind a word, as in the onboarding and enrollment copy. */
@Composable
fun HighlightedWord(
    text: String,
    highlight: Color = PaperPalette.mustard,
    fontSize: Int = 18
) {
    Box(
        modifier = Modifier
            .drawBehind {
                drawRect(
                    color = highlight.copy(alpha = 0.55f),
                    topLeft = Offset(0f, size.height * 0.18f),
                    size = Size(size.width, size.height * 0.78f)
                )
            }
            .padding(horizontal = 3.dp)
    ) {
        Text(
            text = text,
            fontFamily = KufamFamily,
            fontWeight = FontWeight.Bold,
            fontSize = fontSize.sp,
            color = PaperPalette.ink
        )
    }
}

// ---------------------------------------------------------------------------------------------
// Graph paper strip with the live waveform
// ---------------------------------------------------------------------------------------------

/**
 * The blue graph-paper strip from the mockups: grid, waveform, a header row on top and an optional
 * score ruler underneath.
 */
@Composable
fun GraphPaperStrip(
    amplitudes: List<Float>,
    modifier: Modifier = Modifier,
    rotation: Float = -0.8f,
    headerLeft: String? = null,
    headerRight: String? = null,
    footerLeft: String? = null,
    footerRight: String? = null,
    waveColor: Color = PaperPalette.teal,
    height: Dp = 150.dp
) {
    val shape = RoundedCornerShape(18.dp)
    Box(
        modifier = modifier
            .shadow(6.dp, shape, clip = false, ambientColor = PaperPalette.ink, spotColor = PaperPalette.ink)
            .background(PaperPalette.graphPaper, shape)
    ) {
        val gridInk = PaperPalette.graphLine
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(height)
                .drawBehind {
                    // Graph grid
                    val step = 18f
                    var gx = 0f
                    while (gx < size.width) {
                        drawLine(gridInk.copy(alpha = 0.55f), Offset(gx, 0f), Offset(gx, size.height), 0.8f)
                        gx += step
                    }
                    var gy = 0f
                    while (gy < size.height) {
                        drawLine(gridInk.copy(alpha = 0.55f), Offset(0f, gy), Offset(size.width, gy), 0.8f)
                        gy += step
                    }
                    // Waveform
                    if (amplitudes.size > 1) {
                        val midY = size.height * 0.52f
                        val dx = size.width / (amplitudes.size - 1).toFloat()
                        val path = Path()
                        amplitudes.forEachIndexed { i, amp ->
                            val y = midY - (amp.coerceIn(0f, 1f) - 0.5f) * size.height * 0.62f
                            if (i == 0) path.moveTo(0f, y) else path.lineTo(i * dx, y)
                        }
                        drawPath(path, color = waveColor, style = Stroke(width = 2.6f))
                    }
                }
        )
        Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                MicroLabel(headerLeft.orEmpty(), color = waveColor)
                MicroLabel(headerRight.orEmpty())
            }
            Spacer(Modifier.height(height - 46.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                MicroLabel(footerLeft.orEmpty(), color = waveColor)
                MicroLabel(footerRight.orEmpty())
            }
        }
    }
}

/** Thin ruler with a threshold marker, used under the live score. */
@Composable
fun ScoreRuler(
    score: Float,
    threshold: Float,
    modifier: Modifier = Modifier,
    trackColor: Color = PaperPalette.graphLine,
    markerColor: Color = PaperPalette.red
) {
    val dotInk = PaperPalette.ink
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(16.dp)
            .drawBehind {
                val y = size.height * 0.4f
                drawLine(trackColor, Offset(0f, y), Offset(size.width, y), 2f)
                val tx = size.width * threshold.coerceIn(0f, 1f)
                drawLine(markerColor, Offset(tx, y - 8f), Offset(tx, y + 8f), 2f)
                val sx = size.width * score.coerceIn(0f, 1f)
                drawCircle(dotInk, radius = 4f, center = Offset(sx, y))
            }
    )
}

// ---------------------------------------------------------------------------------------------
// Buttons: the torn red CTA and the dark ink CTA
// ---------------------------------------------------------------------------------------------

@Composable
fun TornCtaButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    background: Color = PaperPalette.red,
    contentColor: Color = PaperPalette.paper,
    seed: Int = 31,
    height: Dp = 58.dp
) {
    val shape = RoundedCornerShape(18.dp)
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .shadow(6.dp, shape, clip = false, ambientColor = PaperPalette.ink, spotColor = PaperPalette.ink)
            .background(background, shape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            fontFamily = KufamFamily,
            fontWeight = FontWeight.Black,
            fontSize = 22.sp,
            color = contentColor
        )
    }
}

@Composable
fun SmallPaperButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    seed: Int = 41
) {
    PaperPill(modifier = modifier, onClick = onClick, seed = seed) {
        Text(
            text = text,
            fontFamily = KufamFamily,
            fontWeight = FontWeight.SemiBold,
            fontSize = 13.sp,
            color = PaperPalette.ink
        )
    }
}

/** Red square with a white numeral, as used in the onboarding steps. */
@Composable
fun NumberBadge(number: Int, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .size(26.dp)
            .background(PaperPalette.red, RoundedCornerShape(8.dp)),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = number.toString(),
            fontFamily = KufamFamily,
            fontWeight = FontWeight.Black,
            fontSize = 15.sp,
            color = PaperPalette.paper
        )
    }
}

/** Big display number with the percent sign set smaller, off-register like printed ink. */
@Composable
fun BigNumber(
    value: String,
    suffix: String? = null,
    modifier: Modifier = Modifier,
    color: Color = PaperPalette.ink,
    size: Int = 64
) {
    Row(modifier = modifier, verticalAlignment = Alignment.Bottom) {
        Text(
            text = value,
            fontFamily = KufamFamily,
            fontWeight = FontWeight.Black,
            fontSize = size.sp,
            color = color,
            modifier = Modifier.drawBehind {
                // Off-register ghost print
                drawRect(Color.Transparent)
            }
        )
        if (suffix != null) {
            Text(
                text = suffix,
                fontFamily = KufamFamily,
                fontWeight = FontWeight.Bold,
                fontSize = (size * 0.45f).sp,
                color = PaperPalette.red,
                modifier = Modifier.padding(bottom = size.dp * 0.28f)
            )
        }
    }
}

/** Section header: mono micro label on the start side, Arabic title on the other. */
@Composable
fun PaperSectionHeader(
    micro: String,
    titleAr: String,
    titleEn: String,
    modifier: Modifier = Modifier
) {
    val lang = LocalAppLanguage.current
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        MicroLabel(micro)
        Text(
            text = tr(lang, titleAr, titleEn),
            fontFamily = KufamFamily,
            fontWeight = FontWeight.Bold,
            fontSize = 13.sp,
            color = PaperPalette.inkSoft
        )
    }
}
