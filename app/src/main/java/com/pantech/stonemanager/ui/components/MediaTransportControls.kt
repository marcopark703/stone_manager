package com.pantech.stonemanager.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.pantech.stonemanager.ui.theme.LocalStonePalette

/**
 * Previous / play-pause / next for whatever player is running (YouTube Music, Spotify…).
 *
 * Apple Control Center layout: two plain glyph buttons either side of one filled play/pause circle.
 * No per-button cards or borders, so a narrow Fold5 cover screen keeps the three glyphs centred and
 * evenly spaced instead of clipping the outer two.
 */
@Composable
fun MediaTransportRow(
    isPlaying: Boolean,
    onPrevious: () -> Unit,
    onPlayPause: () -> Unit,
    onNext: () -> Unit,
    modifier: Modifier = Modifier,
    compact: Boolean = false
) {
    val palette = LocalStonePalette.current
    val circle = if (compact) 46.dp else 52.dp
    val glyph = if (compact) 26.dp else 30.dp

    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        GlyphButton(
            icon = Icons.Rounded.SkipPrevious,
            description = "이전 곡",
            onClick = onPrevious,
            iconSize = glyph,
            hitSize = circle
        )
        Box(modifier = Modifier.size(if (compact) 18.dp else 24.dp))
        val centerFill by animateColorAsState(
            targetValue = if (isPlaying) palette.accentBlue else palette.fillTertiary,
            label = "transport_center"
        )
        Box(
            modifier = Modifier
                .size(circle)
                .clip(CircleShape)
                .background(centerFill)
                .clickable(onClick = onPlayPause),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                contentDescription = if (isPlaying) "일시정지" else "재생",
                tint = Color.White,
                modifier = Modifier.size(glyph)
            )
        }
        Box(modifier = Modifier.size(if (compact) 18.dp else 24.dp))
        GlyphButton(
            icon = Icons.Rounded.SkipNext,
            description = "다음 곡",
            onClick = onNext,
            iconSize = glyph,
            hitSize = circle
        )
    }
}

@Composable
private fun GlyphButton(
    icon: ImageVector,
    description: String,
    onClick: () -> Unit,
    iconSize: Dp,
    hitSize: Dp
) {
    val palette = LocalStonePalette.current
    Box(
        modifier = Modifier
            .size(hitSize)
            .clip(CircleShape)
            .clickable(onClick = onClick)
            .background(Color.Transparent),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = description,
            tint = palette.textPrimary,
            modifier = Modifier.size(iconSize)
        )
    }
}
