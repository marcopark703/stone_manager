package com.pantech.stonemanager.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.pantech.stonemanager.ui.theme.LocalStonePalette

/**
 * v2.2.0 mini media transport bar: 이전 곡 · 가운데 원형 재생/일시정지 · 다음 곡.
 *
 * Restrained hanji/ink/brass styling to sit under the STONE photo: one slim paper capsule with a
 * single hairline border, two quiet ink glyphs, and one round center button that turns brass while
 * paused / ink with a brass pause glyph while playing. Wired to the same AudioManager media-key
 * dispatch as before (the host passes manager.mediaPrevious / mediaTogglePlayPause / mediaNext).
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
    val circle = if (compact) 38.dp else 44.dp
    val sideIcon = if (compact) 23.dp else 26.dp
    val centerIcon = if (compact) 21.dp else 24.dp
    val gap = if (compact) 18.dp else 26.dp
    val capsule = RoundedCornerShape(50)

    Row(
        modifier = modifier
            .height(circle + 12.dp)
            .clip(capsule)
            .background(palette.card)
            .border(1.dp, palette.border, capsule)
            .padding(horizontal = 10.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        GlyphButton(
            icon = Icons.Rounded.SkipPrevious,
            description = "이전 곡",
            onClick = onPrevious,
            iconSize = sideIcon,
            hitSize = circle
        )
        Spacer(modifier = Modifier.width(gap))
        val centerFill by animateColorAsState(
            targetValue = if (isPlaying) palette.ink else palette.brass,
            animationSpec = tween(durationMillis = 220),
            label = "transport_center_fill"
        )
        val centerTint by animateColorAsState(
            targetValue = if (isPlaying) palette.brass else palette.card,
            animationSpec = tween(durationMillis = 220),
            label = "transport_center_tint"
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
                tint = centerTint,
                modifier = Modifier.size(centerIcon)
            )
        }
        Spacer(modifier = Modifier.width(gap))
        GlyphButton(
            icon = Icons.Rounded.SkipNext,
            description = "다음 곡",
            onClick = onNext,
            iconSize = sideIcon,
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
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = description,
            tint = palette.ink.copy(alpha = 0.72f),
            modifier = Modifier.size(iconSize)
        )
    }
}
