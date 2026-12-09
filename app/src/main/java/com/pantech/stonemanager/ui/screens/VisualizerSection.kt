package com.pantech.stonemanager.ui.screens

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.pantech.stonemanager.StoneUiState
import com.pantech.stonemanager.data.AudioOutputMode
import com.pantech.stonemanager.permissions.PermissionSnapshot
import com.pantech.stonemanager.permissions.StonePermissions
import com.pantech.stonemanager.ui.components.GlassCard
import com.pantech.stonemanager.ui.components.PermissionWarningBanner
import com.pantech.stonemanager.ui.components.SectionHeader
import com.pantech.stonemanager.ui.components.TactilePillSlider
import com.pantech.stonemanager.ui.theme.LocalStonePalette
import com.pantech.stonemanager.visualizer.VisualizerMode
import kotlin.math.roundToInt

@Composable
fun VisualizerSection(
    state: StoneUiState,
    permissions: PermissionSnapshot,
    onRequestAudioPermission: () -> Unit,
    onToggleVisualizer: () -> Unit,
    onUpdateConfig: (throttleMs: Int, latencyOffsetMs: Int, sensitivity: Float) -> Unit,
    onSelectMode: (VisualizerMode) -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalStonePalette.current
    val context = LocalContext.current
    val vis = state.visualizer
    val activeColor = Color(vis.currentRed, vis.currentGreen, vis.currentBlue)
    val isPulse = state.visualizerMode == VisualizerMode.BEAT_PULSE

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        if (!permissions.recordAudioGranted) {
            PermissionWarningBanner(
                title = "내부 오디오 출력 분석 권한 필요",
                description = "Android Visualizer API(audioSessionId = 0)로 유튜브 뮤직·스포티파이 출력을 분석하려면 RECORD_AUDIO 권한이 필요합니다. (마이크 녹음 없이 출력 믹스 FFT만 읽습니다.)",
                actionLabel = "권한 요청",
                onAction = onRequestAudioPermission,
                onSettings = { StonePermissions.openAppSettings(context) }
            )
        }

        // Control + Live Spectrum Card
        GlassCard {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "유튜브 뮤직 비트 연동",
                            style = MaterialTheme.typography.titleMedium,
                            color = palette.textPrimary,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        // Fixed-size badge: the same box is always laid out, only its alpha changes,
                        // so the title row can never reflow when beats come and go.
                        BeatBadge(isBeat = vis.isBeat, accent = activeColor)
                    }
                    Text(
                        text = buildString {
                            if (vis.isRunning) {
                                append("실행 중 · ")
                                if (isPulse) {
                                    append("비트당 2패킷 · ")
                                }
                                append("%.1f".format(vis.packetsPerSecond))
                                append(" pkt/s")
                                if (isPulse && vis.estimatedBpm > 0) {
                                    append(" · 약 ")
                                    append(vis.estimatedBpm)
                                    append(" BPM")
                                }
                            } else {
                                append(
                                    if (isPulse) "Visualizer(0) 저음 피크 → 비트마다 점등·소등"
                                    else "Visualizer(0) 출력 믹스 → 무드등 실시간 보간"
                                )
                            }
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = palette.textSecondary
                    )
                }

                Spacer(modifier = Modifier.width(8.dp))

                Button(
                    onClick = {
                        if (!permissions.recordAudioGranted) {
                            onRequestAudioPermission()
                        } else {
                            onToggleVisualizer()
                        }
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (vis.isRunning) palette.accentRed else palette.accentBlue,
                        contentColor = Color.White
                    ),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Icon(
                        imageVector = if (vis.isRunning) Icons.Rounded.Stop else Icons.Rounded.PlayArrow,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(if (vis.isRunning) "중지" else "시작", fontWeight = FontWeight.SemiBold)
                }
            }

            if (vis.error != null) {
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = vis.error,
                    style = MaterialTheme.typography.bodyMedium,
                    color = palette.accentRed
                )
            }

            Spacer(modifier = Modifier.height(18.dp))

            // 3-band Bass / Mid / High tactile energy meters
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SpectrumBandBar(
                    label = "저음 / 비트 (20~250 Hz)",
                    energy = vis.bassEnergy,
                    accent = activeColor
                )
                SpectrumBandBar(
                    label = "중음 / 보컬 (250~2000 Hz)",
                    energy = vis.midEnergy,
                    accent = palette.accentBlue
                )
                SpectrumBandBar(
                    label = "고음 / 심벌 (2000 Hz+)",
                    energy = vis.highEnergy,
                    accent = palette.accentGreen
                )
            }
        }

        // Beat pulse vs smooth flow
        GlassCard {
            SectionHeader(
                title = "비트 반응 방식",
                subtitle = if (isPulse) {
                    "기본값 · 평소 소등, 베이스 쿵쿵에만 점등 (점등 95ms, 최소 간격 240ms)"
                } else {
                    "색이 계속 흐르는 기존 방식 · 120~200ms마다 패킷 전송"
                }
            )
            Spacer(modifier = Modifier.height(12.dp))
            VisualizerMode.entries.forEachIndexed { index, mode ->
                ModeOptionRow(
                    mode = mode,
                    selected = mode == state.visualizerMode,
                    onClick = { onSelectMode(mode) }
                )
                if (index < VisualizerMode.entries.lastIndex) {
                    Spacer(modifier = Modifier.height(8.dp))
                }
            }
            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = if (isPulse) {
                    "점등 색은 현재 무드등 색(${state.lampRed}, ${state.lampGreen}, ${state.lampBlue})과 밝기를 따릅니다. 무드등 탭에서 바꾸면 다음 비트부터 적용됩니다."
                } else {
                    "색이 음악과 무관하게 돌며 번쩍이면 '베이스 비트 펄스'가 맞습니다."
                },
                style = MaterialTheme.typography.bodyMedium,
                color = palette.textSecondary
            )
        }

        // Throttling + Latency compensation sliders
        GlassCard {
            SectionHeader(
                title = "싱크 보정 · 부하",
                subtitle = "A2DP 오디오 지연 보정과 SPP 전송량"
            )
            Spacer(modifier = Modifier.height(14.dp))

            TactilePillSlider(
                value = state.visualizerLatencyOffsetMs,
                range = -250..250,
                label = "오디오 지연(ms) 보정",
                valueText = if (state.visualizerLatencyOffsetMs >= 0) "+${state.visualizerLatencyOffsetMs} ms" else "${state.visualizerLatencyOffsetMs} ms",
                icon = Icons.Rounded.GraphicEq,
                accentColor = palette.accentAmber,
                onValueChange = {
                    onUpdateConfig(state.visualizerThrottleMs, it, state.visualizerSensitivity)
                },
                onValueChangeFinished = {
                    onUpdateConfig(state.visualizerThrottleMs, it, state.visualizerSensitivity)
                }
            )

            Spacer(modifier = Modifier.height(12.dp))

            val sensPercent = (state.visualizerSensitivity * 100).roundToInt().coerceIn(50, 250)
            TactilePillSlider(
                value = sensPercent,
                range = 50..250,
                label = "비트 반응 감도",
                valueText = "$sensPercent%",
                icon = Icons.Rounded.Tune,
                accentColor = palette.accentGreen,
                onValueChange = {
                    onUpdateConfig(state.visualizerThrottleMs, state.visualizerLatencyOffsetMs, it / 100f)
                },
                onValueChangeFinished = {
                    onUpdateConfig(state.visualizerThrottleMs, state.visualizerLatencyOffsetMs, it / 100f)
                }
            )

            if (!isPulse) {
                Spacer(modifier = Modifier.height(12.dp))

                TactilePillSlider(
                    value = state.visualizerThrottleMs,
                    range = 120..200,
                    label = "SPP 전송 주기 (부하 제한)",
                    valueText = "${state.visualizerThrottleMs} ms (${(1000f / state.visualizerThrottleMs).roundToInt()} Hz)",
                    icon = Icons.Rounded.Timer,
                    accentColor = palette.accentBlue,
                    onValueChange = {
                        onUpdateConfig(it, state.visualizerLatencyOffsetMs, state.visualizerSensitivity)
                    },
                    onValueChangeFinished = {
                        onUpdateConfig(it, state.visualizerLatencyOffsetMs, state.visualizerSensitivity)
                    }
                )
            } else {
                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    text = "펄스 모드는 비트당 점등·소등 2패킷만 보내므로 전송 주기 설정이 필요 없습니다.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = palette.textSecondary
                )
            }

            Spacer(modifier = Modifier.height(14.dp))
            AudioOutputStatusLine(state = state)
        }
    }
}

/**
 * Always-laid-out BEAT indicator. Its box keeps a constant size and only fades between
 * idle and lit, so the surrounding Row never changes height or wraps at narrow widths
 * (e.g. the Z Fold5 cover screen).
 */
@Composable
private fun BeatBadge(isBeat: Boolean, accent: Color) {
    val palette = LocalStonePalette.current
    val beatAlpha by animateFloatAsState(
        targetValue = if (isBeat) 1f else 0f,
        animationSpec = tween(durationMillis = 90),
        label = "beat_badge"
    )
    Box(
        modifier = Modifier
            .size(width = 48.dp, height = 18.dp)
            .clip(RoundedCornerShape(6.dp))
            .background(accent.copy(alpha = 0.10f + 0.75f * beatAlpha))
            .border(1.dp, accent.copy(alpha = 0.28f + 0.55f * beatAlpha), RoundedCornerShape(6.dp)),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = "BEAT",
            style = MaterialTheme.typography.labelSmall,
            color = lerp(palette.textTertiary, Color.White, beatAlpha),
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Clip
        )
    }
}

@Composable
private fun ModeOptionRow(
    mode: VisualizerMode,
    selected: Boolean,
    onClick: () -> Unit
) {
    val palette = LocalStonePalette.current
    val shape = RoundedCornerShape(14.dp)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(if (selected) palette.accentBlue.copy(alpha = 0.12f) else palette.sliderTrack.copy(alpha = 0.5f))
            .border(1.dp, if (selected) palette.accentBlue.copy(alpha = 0.55f) else palette.hairlineBorder, shape)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        RadioButton(
            selected = selected,
            onClick = onClick,
            colors = RadioButtonDefaults.colors(
                selectedColor = palette.accentBlue,
                unselectedColor = palette.textTertiary
            )
        )
        Spacer(modifier = Modifier.width(6.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = if (mode == VisualizerMode.BEAT_PULSE) "${mode.labelKo} (기본)" else mode.labelKo,
                style = MaterialTheme.typography.titleSmall,
                color = palette.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = mode.descriptionKo,
                style = MaterialTheme.typography.bodySmall,
                color = palette.textSecondary
            )
        }
    }
}

@Composable
private fun AudioOutputStatusLine(state: StoneUiState) {
    val palette = LocalStonePalette.current
    val lampOnly = state.audioOutputMode == AudioOutputMode.LAMP_ONLY
    val (text, tint) = when {
        lampOnly -> "무드등·충전 전용 · 음악은 폰/다른 스피커로 재생" to palette.textSecondary
        state.isA2dpConnected -> "스톤 스피커로 재생 중 (A2DP 연결됨)" to palette.accentGreen
        state.isA2dpConnecting -> "스톤 오디오 연결 중…" to palette.accentAmber
        state.a2dpMessage != null -> state.a2dpMessage to palette.accentAmber
        else -> "스톤 오디오 미연결 · 연결 설정에서 A2DP를 켤 수 있습니다" to palette.textTertiary
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .alpha(if (lampOnly) 0.85f else 1f),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Icon(
            imageVector = Icons.Rounded.GraphicEq,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(16.dp)
        )
        Text(
            text = text,
            style = MaterialTheme.typography.bodySmall,
            color = tint
        )
    }
}

@Composable
private fun SpectrumBandBar(
    label: String,
    energy: Float,
    accent: Color
) {
    val palette = LocalStonePalette.current
    val animated by animateFloatAsState(
        targetValue = energy.coerceIn(0f, 1f),
        animationSpec = spring(stiffness = Spring.StiffnessMedium),
        label = "band_bar"
    )
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium,
                color = palette.textSecondary
            )
            Text(
                text = "${(animated * 100).roundToInt()}%",
                style = MaterialTheme.typography.labelMedium,
                color = palette.textPrimary
            )
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(12.dp)
                .clip(CircleShape)
                .background(palette.sliderTrack)
                .border(0.5.dp, palette.hairlineBorder, CircleShape)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(animated)
                    .height(12.dp)
                    .clip(CircleShape)
                    .background(
                        Brush.horizontalGradient(
                            listOf(accent.copy(alpha = 0.65f), accent)
                        )
                    )
            )
        }
    }
}
