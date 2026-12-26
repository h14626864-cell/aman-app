package com.example.ui.components

import android.os.Build
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.model.RiskLevel
import com.example.ui.theme.DarkBgBase
import com.example.ui.theme.DarkKeySurface
import com.example.ui.theme.LightBgBase
import com.example.ui.theme.LocalLiquidGlass
import com.example.ui.theme.PaperPalette

/**
 * The cardboard ground the whole app sits on.
 *
 * Kept under the old name and signature so every screen that already called it gets the collage
 * backdrop without a single call site changing. When a live call needs attention, the verdict colour
 * is washed over the cardboard like a stamped tint instead of the old glowing aurora.
 */
@Composable
fun LiquidAuroraBackground(
    modifier: Modifier = Modifier,
    accentOverride: Color? = null,
    content: @Composable BoxScope.() -> Unit
) {
    val animatedOverride by animateColorAsState(
        targetValue = accentOverride ?: Color.Transparent,
        animationSpec = spring(stiffness = Spring.StiffnessLow),
        label = "ambient_tint"
    )
    PaperBackground(modifier = modifier) {
        if (animatedOverride.alpha > 0.01f) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .drawBehind {
                        drawRect(
                            brush = Brush.verticalGradient(
                                colorStops = arrayOf(
                                    0.0f to animatedOverride.copy(alpha = 0.18f),
                                    0.45f to animatedOverride.copy(alpha = 0.06f),
                                    1.0f to Color.Transparent
                                )
                            )
                        )
                    }
            )
        }
        content()
    }
}

/**
 * A piece of paper glued onto the cardboard.
 *
 * The paper-collage pass replaced the old glass surface here, but the signature is unchanged on
 * purpose: every screen already asks for a card this way, so the whole app re-skinned without
 * touching behaviour. Big cards are torn, small pills are scissor-cut.
 */
@Composable
fun LiquidGlassCard(
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 20.dp,
    accentTint: Color? = null,
    strong: Boolean = false,
    elevation: Dp = 0.dp,
    onClick: (() -> Unit)? = null,
    content: @Composable BoxScope.() -> Unit
) {
    val seed = (modifier.hashCode() and 0x7fffffff) % 97 + 3
    val torn = cornerRadius >= 14.dp
    val shape: Shape = if (torn) TornPaperShape(seed = seed) else ScissorCutShape(seed = seed)
    val fill = if (strong) PaperPalette.paperWarm else PaperPalette.paper
    val clickMod = if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier

    Box(
        modifier = modifier
            .shadow(
                elevation = if (elevation > 0.dp) elevation else 5.dp,
                shape = shape,
                clip = false,
                ambientColor = PaperPalette.ink,
                spotColor = PaperPalette.ink
            )
            .background(fill, shape)
            .then(clickMod)
    ) {
        if (accentTint != null) {
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .drawBehind {
                        drawRect(
                            color = accentTint.copy(alpha = 0.75f),
                            topLeft = Offset(0f, 0f),
                            size = Size(size.width, 3.dp.toPx())
                        )
                    }
            )
        }
        content()
    }
}

@Composable
fun LiquidGlassPill(
    modifier: Modifier = Modifier,
    accentTint: Color? = null,
    onClick: (() -> Unit)? = null,
    content: @Composable BoxScope.() -> Unit
) {
    val seed = (modifier.hashCode() and 0x7fffffff) % 89 + 5
    val shape = ScissorCutShape(seed = seed, notch = 1.4.dp)
    val fill = accentTint?.copy(alpha = 0.16f) ?: PaperPalette.paperWarm
    val clickMod = if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier
    Box(
        modifier = modifier
            .shadow(3.dp, shape, clip = false, ambientColor = PaperPalette.ink, spotColor = PaperPalette.ink)
            .background(fill, shape)
            .then(clickMod)
    ) {
        if (accentTint != null) {
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .drawBehind {
                        drawRect(
                            color = accentTint.copy(alpha = 0.55f),
                            topLeft = Offset(0f, size.height - 2.5f),
                            size = Size(size.width, 2.5f)
                        )
                    }
            )
        }
        content()
    }
}

/**
 * Native iOS-style circular matte translucent button (used for Keypad & In-Call controls).
 */
@Composable
fun LiquidGlassCircleButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 56.dp,
    accentTint: Color? = null,
    content: @Composable BoxScope.() -> Unit
) {
    // A punched paper disc, the way the mockups' dial pad keys look: cream stock, real shadow,
    // and a faint printed ring instead of a glass rim.
    val fillColor = when {
        accentTint != null -> accentTint.copy(alpha = 0.18f)
        else -> PaperPalette.paperWarm
    }
    val ringColor = accentTint?.copy(alpha = 0.55f) ?: PaperPalette.inkFaint.copy(alpha = 0.35f)

    Box(
        modifier = modifier
            .size(size)
            .shadow(4.dp, CircleShape, clip = false, ambientColor = PaperPalette.ink, spotColor = PaperPalette.ink)
            .background(fillColor, CircleShape)
            .border(width = 0.8.dp, color = ringColor, shape = CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
        content = content
    )
}


/** Verdict colour for a risk level, in stamp ink. */
@Composable
fun riskColorFor(level: RiskLevel): Color {
    val glass = LocalLiquidGlass.current
    return when (level) {
        RiskLevel.LISTENING -> glass.listening
        RiskLevel.SAFE -> glass.safe
        RiskLevel.SUSPICIOUS -> glass.suspicious
        RiskLevel.DANGER -> glass.danger
    }
}

/**
 * Subtle, crisp acoustic equalizer bars (clean Apple Voice Memos / Dynamic Island style).
 */
@Composable
fun LiveWaveformVisualizer(
    amplitudes: List<Float>,
    color: Color,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        if (amplitudes.isEmpty()) return@Canvas
        val count = amplitudes.size
        val gap = 3.dp.toPx()
        val barWidth = ((size.width - gap * (count - 1)) / count).coerceAtLeast(2.dp.toPx())
        val centerY = size.height / 2f

        for (i in 0 until count) {
            val amp = amplitudes[i].coerceIn(0.10f, 1f)
            val barH = (size.height * amp).coerceAtLeast(4.dp.toPx())
            val x = i * (barWidth + gap)
            val top = centerY - barH / 2f
            drawRoundRect(
                color = color.copy(alpha = 0.45f + 0.55f * amp),
                topLeft = Offset(x, top),
                size = Size(barWidth, barH),
                cornerRadius = CornerRadius(barWidth / 2f, barWidth / 2f)
            )
        }
    }
}

/**
 * Clean minimal circular progress ring.
 */
@Composable
fun WarmupProgressRing(
    progress: Float,
    color: Color,
    modifier: Modifier = Modifier,
    strokeWidth: Dp = 3.dp,
    centerContent: @Composable BoxScope.() -> Unit = {}
) {
    val animatedProgress by animateFloatAsState(
        targetValue = progress.coerceIn(0f, 1f),
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "warmup_ring"
    )
    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        Canvas(modifier = Modifier.fillMaxSize().padding(strokeWidth / 2)) {
            val stroke = Stroke(width = strokeWidth.toPx(), cap = StrokeCap.Round)
            drawArc(
                color = color.copy(alpha = 0.16f),
                startAngle = 0f,
                sweepAngle = 360f,
                useCenter = false,
                style = stroke
            )
            drawArc(
                color = color,
                startAngle = -90f,
                sweepAngle = 360f * animatedProgress,
                useCenter = false,
                style = stroke
            )
        }
        centerContent()
    }
}
