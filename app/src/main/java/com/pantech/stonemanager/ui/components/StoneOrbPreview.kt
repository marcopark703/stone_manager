package com.pantech.stonemanager.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.pantech.stonemanager.protocol.MoodColorType
import com.pantech.stonemanager.ui.theme.LocalStonePalette
import kotlin.math.PI
import kotlin.math.sin

/**
 * Live sculptural preview of the Pantech SKY STONE (SL-100) pebble silhouette.
 * Reflects lamp power, brightness, active RGB color, and animated pattern behavior.
 */
@Composable
fun StoneOrbPreview(
    lampOn: Boolean,
    brightness: Int,
    pattern: MoodColorType,
    red: Int,
    green: Int,
    blue: Int,
    isBeat: Boolean = false,
    size: Dp = 180.dp,
    onTogglePower: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val palette = LocalStonePalette.current
    val infinite = rememberInfiniteTransition(label = "stone_pattern")
    val phase by infinite.animateFloat(
        initialValue = 0f,
        targetValue = (2 * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 3600, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "phase"
    )

    val patternColor = remember(lampOn, pattern, red, green, blue, phase) {
        if (!lampOn) {
            Color(0xFF2B2E38)
        } else {
            when (pattern) {
                MoodColorType.SOLID -> Color(red, green, blue)
                MoodColorType.CANDLE -> {
                    val flicker = 0.85f + 0.15f * sin(phase * 3f)
                    Color(
                        red = (255 * flicker).toInt().coerceIn(0, 255),
                        green = (152 * flicker).toInt().coerceIn(0, 255),
                        blue = (62 * flicker).toInt().coerceIn(0, 255)
                    )
                }
                MoodColorType.AURORA -> {
                    val t = (sin(phase) + 1f) * 0.5f
                    lerpColor(Color(0xFF4BE3B0), Color(0xFF7B6CFF), t)
                }
                MoodColorType.SEA_WAVE -> {
                    val t = (sin(phase) + 1f) * 0.5f
                    lerpColor(Color(0xFF29A8FF), Color(0xFF56E0E0), t)
                }
                MoodColorType.FIREFLY -> {
                    val t = (sin(phase * 1.6f) + 1f) * 0.5f
                    lerpColor(Color(0xFFD6E676), Color(0xFFFFB84D), t)
                }
            }
        }
    }

    val animatedCoreColor by animateColorAsState(
        targetValue = patternColor,
        animationSpec = spring(stiffness = Spring.StiffnessLow),
        label = "core_color"
    )

    val glowAlphaTarget = if (lampOn) {
        (0.25f + (brightness / 100f) * 0.65f + if (isBeat) 0.10f else 0f).coerceIn(0.15f, 1f)
    } else {
        0.04f
    }
    val glowAlpha by animateFloatAsState(
        targetValue = glowAlphaTarget,
        animationSpec = spring(dampingRatio = 0.8f, stiffness = Spring.StiffnessMediumLow),
        label = "glow_alpha"
    )
    val beatScale by animateFloatAsState(
        targetValue = if (lampOn && isBeat) 1.04f else 1f,
        animationSpec = spring(dampingRatio = 0.6f, stiffness = Spring.StiffnessMedium),
        label = "beat_scale"
    )

    Box(
        modifier = modifier
            .size(size)
            .then(
                if (onTogglePower != null) {
                    Modifier.clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = onTogglePower
                    )
                } else Modifier
            ),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = this.size.width
            val h = this.size.height
            val cx = w / 2f
            val cy = h / 2f
            val baseRadius = (minOf(w, h) * 0.34f) * beatScale

            // Soft outer ambient halo
            if (lampOn) {
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            animatedCoreColor.copy(alpha = glowAlpha * 0.45f),
                            animatedCoreColor.copy(alpha = glowAlpha * 0.14f),
                            Color.Transparent
                        ),
                        center = Offset(cx, cy),
                        radius = baseRadius * 1.75f
                    ),
                    radius = baseRadius * 1.75f,
                    center = Offset(cx, cy)
                )
            }

            // Organic pebble contour inspired by SKY STONE SL-100
            val pebblePath = Path().apply {
                val rx = baseRadius * 1.06f
                val ry = baseRadius * 0.92f
                moveTo(cx, cy - ry)
                cubicTo(
                    cx + rx * 0.72f, cy - ry,
                    cx + rx, cy - ry * 0.42f,
                    cx + rx, cy + ry * 0.08f
                )
                cubicTo(
                    cx + rx, cy + ry * 0.68f,
                    cx + rx * 0.56f, cy + ry,
                    cx, cy + ry
                )
                cubicTo(
                    cx - rx * 0.56f, cy + ry,
                    cx - rx, cy + ry * 0.68f,
                    cx - rx, cy + ry * 0.08f
                )
                cubicTo(
                    cx - rx, cy - ry * 0.42f,
                    cx - rx * 0.72f, cy - ry,
                    cx, cy - ry
                )
                close()
            }

            val fillBrush = if (lampOn) {
                Brush.radialGradient(
                    colors = listOf(
                        lerpColor(animatedCoreColor, Color.White, 0.38f).copy(alpha = glowAlpha.coerceAtLeast(0.45f)),
                        animatedCoreColor.copy(alpha = (glowAlpha * 0.92f).coerceIn(0.35f, 0.98f)),
                        lerpColor(animatedCoreColor, Color.Black, 0.35f).copy(alpha = 0.95f)
                    ),
                    center = Offset(cx - baseRadius * 0.22f, cy - baseRadius * 0.24f),
                    radius = baseRadius * 1.45f
                )
            } else {
                Brush.radialGradient(
                    colors = listOf(
                        if (palette.isDark) Color(0xFF2D313B) else Color(0xFFDCDFE6),
                        if (palette.isDark) Color(0xFF1A1C23) else Color(0xFFC5C9D4)
                    ),
                    center = Offset(cx - baseRadius * 0.2f, cy - baseRadius * 0.2f),
                    radius = baseRadius * 1.35f
                )
            }

            drawPath(path = pebblePath, brush = fillBrush)

            // Subtle inner specular highlight at top-left
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        Color.White.copy(alpha = if (lampOn) 0.32f else 0.14f),
                        Color.Transparent
                    ),
                    center = Offset(cx - baseRadius * 0.28f, cy - baseRadius * 0.34f),
                    radius = baseRadius * 0.62f
                ),
                radius = baseRadius * 0.62f,
                center = Offset(cx - baseRadius * 0.28f, cy - baseRadius * 0.34f)
            )

            // Crisp hairline rim
            drawPath(
                path = pebblePath,
                color = if (lampOn) Color.White.copy(alpha = 0.28f) else palette.hairlineBorder,
                style = Stroke(width = 1.5f)
            )
        }

        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = if (lampOn) "$brightness%" else "OFF",
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                color = if (lampOn) Color.White else palette.textSecondary
            )
            if (lampOn) {
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = pattern.labelKo,
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White.copy(alpha = 0.82f)
                )
            }
        }
    }
}

private fun lerpColor(a: Color, b: Color, t: Float): Color {
    val f = t.coerceIn(0f, 1f)
    return Color(
        red = a.red + (b.red - a.red) * f,
        green = a.green + (b.green - a.green) * f,
        blue = a.blue + (b.blue - a.blue) * f,
        alpha = a.alpha + (b.alpha - a.alpha) * f
    )
}
