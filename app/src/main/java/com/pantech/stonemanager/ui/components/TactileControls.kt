package com.pantech.stonemanager.ui.components

import android.graphics.Color as AndroidColor
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.pantech.stonemanager.ui.theme.LocalStonePalette
import kotlin.math.roundToInt

/**
 * Rounded translucent glass container with 1dp hairline border.
 */
@Composable
fun GlassCard(
    modifier: Modifier = Modifier,
    elevated: Boolean = false,
    contentPadding: Dp = 18.dp,
    content: @Composable ColumnScope.() -> Unit
) {
    val palette = LocalStonePalette.current
    val shape = RoundedCornerShape(24.dp)
    Column(
        modifier = modifier
            .clip(shape)
            .background(if (elevated) palette.cardGlassElevated else palette.cardGlass)
            .border(1.dp, palette.hairlineBorder, shape)
            .padding(contentPadding),
        content = content
    )
}

@Composable
fun SectionHeader(
    title: String,
    subtitle: String? = null,
    trailing: (@Composable () -> Unit)? = null
) {
    val palette = LocalStonePalette.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = palette.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (subtitle != null) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = palette.textSecondary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        if (trailing != null) {
            Spacer(modifier = Modifier.width(8.dp))
            trailing()
        }
    }
}

/**
 * Apple Control Center-inspired chunky horizontal tactile pill slider.
 */
@Composable
fun TactilePillSlider(
    value: Int,
    range: IntRange,
    label: String,
    valueText: String,
    icon: ImageVector,
    accentColor: Color,
    enabled: Boolean = true,
    onValueChange: (Int) -> Unit,
    onValueChangeFinished: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalStonePalette.current
    val haptic = LocalHapticFeedback.current
    var widthPx by remember { mutableFloatStateOf(1f) }
    var isDragging by remember { mutableStateOf(false) }

    val span = (range.last - range.first).coerceAtLeast(1)
    val fractionTarget = ((value - range.first).toFloat() / span).coerceIn(0f, 1f)
    val fraction by animateFloatAsState(
        targetValue = fractionTarget,
        animationSpec = spring(
            dampingRatio = 0.85f,
            stiffness = if (isDragging) Spring.StiffnessHigh else Spring.StiffnessMediumLow
        ),
        label = "pill_fraction"
    )

    val shape = RoundedCornerShape(20.dp)
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(58.dp)
            .clip(shape)
            .background(palette.sliderTrack)
            .border(1.dp, palette.hairlineBorder, shape)
            .onSizeChanged { widthPx = it.width.toFloat().coerceAtLeast(1f) }
            .pointerInput(enabled, range) {
                if (!enabled) return@pointerInput
                detectTapGestures { offset ->
                    val ratio = (offset.x / widthPx).coerceIn(0f, 1f)
                    val mapped = (range.first + ratio * span).roundToInt().coerceIn(range.first, range.last)
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onValueChange(mapped)
                    onValueChangeFinished(mapped)
                }
            }
            .pointerInput(enabled, range) {
                if (!enabled) return@pointerInput
                var latest = value
                detectDragGestures(
                    onDragStart = { start ->
                        isDragging = true
                        val ratio = (start.x / widthPx).coerceIn(0f, 1f)
                        latest = (range.first + ratio * span).roundToInt().coerceIn(range.first, range.last)
                        onValueChange(latest)
                    },
                    onDrag = { change, _ ->
                        change.consume()
                        val ratio = (change.position.x / widthPx).coerceIn(0f, 1f)
                        val mapped = (range.first + ratio * span).roundToInt().coerceIn(range.first, range.last)
                        if (mapped != latest) {
                            latest = mapped
                            onValueChange(mapped)
                        }
                    },
                    onDragEnd = {
                        isDragging = false
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onValueChangeFinished(latest)
                    },
                    onDragCancel = {
                        isDragging = false
                        onValueChangeFinished(latest)
                    }
                )
            }
    ) {
        // Fill bar
        Box(
            modifier = Modifier
                .fillMaxHeight()
                .fillMaxWidth(fraction.coerceAtLeast(0.03f))
                .background(
                    Brush.horizontalGradient(
                        colors = listOf(
                            accentColor.copy(alpha = if (enabled) 0.78f else 0.3f),
                            accentColor.copy(alpha = if (enabled) 0.95f else 0.35f)
                        )
                    )
                )
        )

        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = label,
                    tint = if (fraction > 0.2f && enabled) Color.White else palette.textPrimary,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                    text = label,
                    style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
                    color = if (fraction > 0.35f && enabled) Color.White else palette.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Text(
                text = valueText,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                color = if (fraction > 0.82f && enabled) Color.White else palette.textPrimary,
                maxLines = 1
            )
        }
    }
}

/**
 * Full HSV 2D color field + hue spectrum bar for precise RGB Mood Lamp control.
 */
@Composable
fun FullRgbColorPicker(
    red: Int,
    green: Int,
    blue: Int,
    onColorPreview: (r: Int, g: Int, b: Int) -> Unit,
    onColorCommit: (r: Int, g: Int, b: Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalStonePalette.current
    val initialHsv = remember(red, green, blue) {
        FloatArray(3).also { AndroidColor.RGBToHSV(red, green, blue, it) }
    }
    var hue by remember(red, green, blue) { mutableFloatStateOf(initialHsv[0]) }
    var sat by remember(red, green, blue) { mutableFloatStateOf(initialHsv[1]) }
    var value by remember(red, green, blue) { mutableFloatStateOf(initialHsv[2].coerceAtLeast(0.25f)) }

    fun emit(commit: Boolean) {
        val rgb = AndroidColor.HSVToColor(floatArrayOf(hue, sat, value))
        val r = AndroidColor.red(rgb)
        val g = AndroidColor.green(rgb)
        val b = AndroidColor.blue(rgb)
        if (commit) onColorCommit(r, g, b) else onColorPreview(r, g, b)
    }

    var boxSize by remember { mutableStateOf(Size(1f, 1f)) }
    var hueWidth by remember { mutableFloatStateOf(1f) }

    Column(modifier = modifier.fillMaxWidth()) {
        // 2D Saturation / Value plane
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(148.dp)
                .clip(RoundedCornerShape(18.dp))
                .border(1.dp, palette.hairlineBorder, RoundedCornerShape(18.dp))
                .onSizeChanged { boxSize = Size(it.width.toFloat().coerceAtLeast(1f), it.height.toFloat().coerceAtLeast(1f)) }
                .pointerInput(Unit) {
                    detectTapGestures { pos ->
                        sat = (pos.x / boxSize.width).coerceIn(0f, 1f)
                        value = (1f - pos.y / boxSize.height).coerceIn(0.15f, 1f)
                        emit(commit = true)
                    }
                }
                .pointerInput(Unit) {
                    detectDragGestures(
                        onDrag = { change, _ ->
                            change.consume()
                            sat = (change.position.x / boxSize.width).coerceIn(0f, 1f)
                            value = (1f - change.position.y / boxSize.height).coerceIn(0.15f, 1f)
                            emit(commit = false)
                        },
                        onDragEnd = { emit(commit = true) },
                        onDragCancel = { emit(commit = true) }
                    )
                }
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val hueColor = Color(AndroidColor.HSVToColor(floatArrayOf(hue, 1f, 1f)))
                drawRoundRect(
                    brush = Brush.horizontalGradient(listOf(Color.White, hueColor)),
                    cornerRadius = CornerRadius(18f, 18f)
                )
                drawRoundRect(
                    brush = Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.85f))),
                    cornerRadius = CornerRadius(18f, 18f)
                )
                val cx = sat * size.width
                val cy = (1f - value) * size.height
                drawCircle(
                    color = Color.White,
                    radius = 12.dp.toPx(),
                    center = Offset(cx, cy),
                    style = androidx.compose.ui.graphics.drawscope.Stroke(width = 2.5.dp.toPx())
                )
                drawCircle(
                    color = Color(red, green, blue),
                    radius = 9.dp.toPx(),
                    center = Offset(cx, cy)
                )
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        // Hue Rainbow Spectrum Bar
        val hueColors = remember {
            listOf(
                Color(0xFFFF3B30),
                Color(0xFFFFCC00),
                Color(0xFF34C759),
                Color(0xFF00C7BE),
                Color(0xFF0A84FF),
                Color(0xFFBF5AF2),
                Color(0xFFFF3B30)
            )
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(34.dp)
                .clip(RoundedCornerShape(17.dp))
                .border(1.dp, palette.hairlineBorder, RoundedCornerShape(17.dp))
                .onSizeChanged { hueWidth = it.width.toFloat().coerceAtLeast(1f) }
                .pointerInput(Unit) {
                    detectTapGestures { pos ->
                        hue = ((pos.x / hueWidth).coerceIn(0f, 1f)) * 360f
                        emit(commit = true)
                    }
                }
                .pointerInput(Unit) {
                    detectDragGestures(
                        onDrag = { change, _ ->
                            change.consume()
                            hue = ((change.position.x / hueWidth).coerceIn(0f, 1f)) * 360f
                            emit(commit = false)
                        },
                        onDragEnd = { emit(commit = true) },
                        onDragCancel = { emit(commit = true) }
                    )
                }
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                drawRoundRect(
                    brush = Brush.horizontalGradient(hueColors),
                    cornerRadius = CornerRadius(17f, 17f)
                )
                val thumbX = (hue / 360f).coerceIn(0f, 1f) * size.width
                drawCircle(
                    color = Color.White,
                    radius = 12.dp.toPx(),
                    center = Offset(thumbX, size.height / 2f),
                    style = androidx.compose.ui.graphics.drawscope.Stroke(width = 3.dp.toPx())
                )
            }
        }
    }
}

@Composable
fun ColorDot(
    color: Color,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalStonePalette.current
    Box(
        modifier = modifier
            .size(34.dp)
            .clip(CircleShape)
            .background(color)
            .border(
                width = if (selected) 2.5.dp else 1.dp,
                color = if (selected) Color.White else palette.hairlineBorder,
                shape = CircleShape
            )
            .pointerInput(Unit) {
                detectTapGestures { onClick() }
            }
    )
}
