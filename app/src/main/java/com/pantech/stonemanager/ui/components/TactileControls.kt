package com.pantech.stonemanager.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pantech.stonemanager.R
import com.pantech.stonemanager.ui.theme.LocalStonePalette
import kotlin.math.roundToInt

/**
 * Paper card: the same surface as `.card` in the web app — `#FAF7F0` on the hanji paper with a
 * single hairline border (`#E3DCCD`) and a 20dp radius.
 */
@Composable
fun GlassCard(
    modifier: Modifier = Modifier,
    elevated: Boolean = false,
    contentPadding: Dp = 18.dp,
    content: @Composable ColumnScope.() -> Unit
) {
    val palette = LocalStonePalette.current
    val shape = RoundedCornerShape(20.dp)
    Column(
        modifier = modifier
            .then(
                if (elevated) {
                    Modifier.shadow(
                        elevation = 6.dp,
                        shape = shape,
                        clip = false,
                        ambientColor = Color(0x1A26211C),
                        spotColor = Color(0x1A26211C)
                    )
                } else {
                    Modifier
                }
            )
            .clip(shape)
            .background(palette.card)
            .border(1.dp, palette.border, shape)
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
                color = palette.ink,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (subtitle != null) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = palette.muted,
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
 * Web `.card-title`: a small tracked label on the left and an optional quiet note on the right.
 */
@Composable
fun CardLabel(
    title: String,
    modifier: Modifier = Modifier,
    trailing: String? = null
) {
    val palette = LocalStonePalette.current
    val style = MaterialTheme.typography.labelSmall.copy(
        fontSize = 11.5.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = 1.2.sp
    )
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = title,
            style = style,
            color = palette.muted,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false)
        )
        if (trailing != null) {
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = trailing,
                style = style,
                color = palette.muted,
                maxLines = 1,
                softWrap = false
            )
        }
    }
}

/**
 * Tactile brass-knob slider, ported from `.track-wrap` / `.knob-range` in the web app:
 * a concave paper rail filled with the sage gradient, with the real SL-100 brass knob
 * ([R.drawable.brass_knob]) riding on top.
 */
@Composable
fun TactileKnobSlider(
    value: Int,
    range: IntRange,
    label: String,
    valueText: String,
    icon: ImageVector,
    onValueChange: (Int) -> Unit,
    onValueChangeFinished: (Int) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    contentDescription: String = label
) {
    val palette = LocalStonePalette.current
    val haptic = LocalHapticFeedback.current
    val span = (range.last - range.first).coerceAtLeast(1)
    val fraction = ((value - range.first).toFloat() / span).coerceIn(0f, 1f)
    val thumbSize = 31.dp
    val thumbPx = with(LocalDensity.current) { thumbSize.toPx() }
    var widthPx by remember { mutableFloatStateOf(1f) }

    fun valueAt(x: Float): Int {
        val usable = (widthPx - thumbPx).coerceAtLeast(1f)
        val f = ((x - thumbPx / 2f) / usable).coerceIn(0f, 1f)
        return (range.first + f * span).roundToInt().coerceIn(range.first, range.last)
    }

    val railShape = RoundedCornerShape(50)
    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = palette.ink.copy(alpha = 0.78f),
                    modifier = Modifier.size(19.dp)
                )
                Text(
                    text = label,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Medium,
                    color = palette.ink,
                    maxLines = 1,
                    softWrap = false
                )
            }
            Text(
                text = valueText,
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium,
                color = palette.muted,
                maxLines = 1,
                softWrap = false
            )
        }
        Spacer(modifier = Modifier.height(10.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(36.dp)
                .onSizeChanged { widthPx = it.width.toFloat().coerceAtLeast(1f) }
                .semantics { this.contentDescription = contentDescription }
                .pointerInput(enabled, range) {
                    if (!enabled) return@pointerInput
                    detectTapGestures { pos ->
                        val mapped = valueAt(pos.x)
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
                            latest = valueAt(start.x)
                            onValueChange(latest)
                        },
                        onDrag = { change, _ ->
                            change.consume()
                            val mapped = valueAt(change.position.x)
                            if (mapped != latest) {
                                latest = mapped
                                onValueChange(mapped)
                            }
                        },
                        onDragEnd = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onValueChangeFinished(latest)
                        },
                        onDragCancel = {
                            onValueChangeFinished(latest)
                        }
                    )
                }
        ) {
            // Concave paper rail with the inset shadow drawn as a darker top hairline.
            Box(
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .fillMaxWidth()
                    .height(15.dp)
                    .clip(railShape)
                    .background(Color(0xFFE8E2D4))
                    .border(1.dp, palette.ink.copy(alpha = 0.19f), railShape)
            ) {
                if (fraction > 0.001f) {
                    Box(
                        modifier = Modifier
                            .fillMaxHeight()
                            .fillMaxWidth(fraction)
                            .clip(railShape)
                            .background(
                                Brush.verticalGradient(
                                    listOf(
                                        Color(0xFFCBD5C5),
                                        Color(0xFFB2C0AA),
                                        Color(0xFF99A990)
                                    )
                                )
                            )
                    )
                }
            }
            // Real brass knob thumb.
            Image(
                painter = painterResource(R.drawable.brass_knob),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .offset { IntOffset((fraction * (widthPx - thumbPx)).roundToInt(), 0) }
                    .size(thumbSize)
                    .shadow(
                        elevation = 5.dp,
                        shape = CircleShape,
                        clip = false,
                        ambientColor = Color(0x4026211C),
                        spotColor = Color(0x4026211C)
                    )
                    .clip(CircleShape)
                    .border(1.5.dp, palette.brassDeep.copy(alpha = 0.55f), CircleShape)
            )
        }
    }
}

/**
 * Web `.mini-pill`: a 42×24 metal pill switch with the brass knob as its thumb. Sage when on,
 * paper-grey when off, springing 18dp across.
 */
@Composable
fun BrassPillSwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    contentDescription: String? = null
) {
    val palette = LocalStonePalette.current
    val haptic = LocalHapticFeedback.current
    val thumbOffset by animateDpAsState(
        targetValue = if (checked) 18.dp else 0.dp,
        animationSpec = tween(durationMillis = 180),
        label = "brass_pill_offset"
    )
    val trackColor by animateColorAsState(
        targetValue = if (checked) palette.sage else Color(0xFFDDD7C9),
        animationSpec = tween(durationMillis = 180),
        label = "brass_pill_track"
    )
    val shape = RoundedCornerShape(50)
    Box(
        modifier = modifier
            .size(width = 42.dp, height = 24.dp)
            .clip(shape)
            .background(trackColor)
            .border(1.dp, if (checked) palette.sage else palette.ink.copy(alpha = 0.16f), shape)
            .toggleable(
                value = checked,
                enabled = enabled,
                role = Role.Switch,
                onValueChange = { next ->
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    onCheckedChange(next)
                }
            )
            .then(
                if (contentDescription != null) {
                    Modifier.semantics { this.contentDescription = contentDescription }
                } else {
                    Modifier
                }
            ),
        contentAlignment = Alignment.CenterStart
    ) {
        Image(
            painter = painterResource(R.drawable.brass_knob),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .padding(start = 2.dp)
                .offset(x = thumbOffset)
                .size(18.dp)
                .shadow(1.5.dp, CircleShape)
                .clip(CircleShape)
        )
    }
}

/**
 * Web `.soft-btn`: paper-coloured quiet button with a hairline border.
 */
@Composable
fun SoftButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    selected: Boolean = false,
    danger: Boolean = false,
    enabled: Boolean = true
) {
    val palette = LocalStonePalette.current
    val shape = RoundedCornerShape(12.dp)
    val background = if (selected) palette.sageSoft else palette.paper
    val borderColor = when {
        selected -> palette.sage
        danger -> palette.bad.copy(alpha = 0.35f)
        else -> palette.border
    }
    val contentColor = when {
        !enabled -> palette.faint
        selected -> palette.deepSage
        danger -> palette.bad
        else -> palette.ink
    }
    Row(
        modifier = modifier
            .heightIn(min = 34.dp)
            .clip(shape)
            .background(background)
            .border(1.dp, borderColor, shape)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 13.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = contentColor,
                modifier = Modifier.size(16.dp)
            )
        }
        Text(
            text = text,
            fontSize = 12.5.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold,
            color = contentColor,
            maxLines = 1,
            softWrap = false
        )
    }
}

/**
 * Web `.chip`: a rounded duration / ramp selector pill.
 */
@Composable
fun ChipButton(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalStonePalette.current
    val shape = RoundedCornerShape(50)
    Box(
        modifier = modifier
            .heightIn(min = 34.dp)
            .clip(shape)
            .background(if (selected) palette.brass.copy(alpha = 0.18f) else palette.paper)
            .border(1.dp, if (selected) palette.brassDeep else palette.border, shape)
            .clickable(onClick = onClick)
            .padding(horizontal = 13.dp, vertical = 7.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            fontSize = 12.5.sp,
            fontWeight = FontWeight.SemiBold,
            color = if (selected) palette.ink else palette.muted,
            maxLines = 1,
            softWrap = false
        )
    }
}

/**
 * Web `.action-btn`: full-width pill for starting / stopping the sleep and sunrise timers.
 * Filled is ink on paper (sleep start); outline is paper with an ink hairline (sunrise reserve).
 */
@Composable
fun PillActionButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    filled: Boolean = true,
    enabled: Boolean = true
) {
    val palette = LocalStonePalette.current
    val shape = RoundedCornerShape(50)
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(48.dp)
            .clip(shape)
            .background(if (filled) palette.ink else palette.paper)
            .border(1.dp, if (filled) palette.ink else palette.ink.copy(alpha = 0.28f), shape)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 16.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            fontSize = 13.5.sp,
            fontWeight = FontWeight.SemiBold,
            color = if (filled) palette.paper else palette.ink,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/**
 * Filled, tinted button used by the connection sheet. Restyled to paper tones: the tint is the
 * sage / brass / red accent from the paper palette.
 */
@Composable
fun TintedButton(
    text: String,
    onClick: () -> Unit,
    tint: Color,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    filled: Boolean = false
) {
    val palette = LocalStonePalette.current
    val container = if (filled) tint else tint.copy(alpha = 0.16f)
    val content = if (filled) {
        if (tint.luminance() > 0.6f) palette.ink else palette.paper
    } else {
        tint
    }
    Row(
        modifier = modifier
            .height(44.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(container)
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = content,
                modifier = Modifier.size(17.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
        }
        Text(
            text = text,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
            color = content,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis
        )
    }
}
