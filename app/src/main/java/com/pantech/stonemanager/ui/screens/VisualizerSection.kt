package com.pantech.stonemanager.ui.screens

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.pantech.stonemanager.StoneUiState
import com.pantech.stonemanager.permissions.PermissionSnapshot
import com.pantech.stonemanager.permissions.StonePermissions
import com.pantech.stonemanager.ui.components.GlassCard
import com.pantech.stonemanager.ui.components.PermissionWarningBanner
import com.pantech.stonemanager.ui.components.SectionHeader
import com.pantech.stonemanager.ui.components.TactilePillSlider
import com.pantech.stonemanager.ui.theme.LocalStonePalette
import kotlin.math.roundToInt

@Composable
fun VisualizerSection(
    state: StoneUiState,
    permissions: PermissionSnapshot,
    onRequestAudioPermission: () -> Unit,
    onToggleVisualizer: () -> Unit,
    onUpdateConfig: (throttleMs: Int, latencyOffsetMs: Int, sensitivity: Float) -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalStonePalette.current
    val context = LocalContext.current
    val vis = state.visualizer
    val activeColor = Color(vis.currentRed, vis.currentGreen, vis.currentBlue)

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
                            color = palette.textPrimary
                        )
                        if (vis.isBeat) {
                            Text(
                                text = "BEAT",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(activeColor)
                                    .padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                    Text(
                        text = if (vis.isRunning) {
                            "실행 중 · ${"%.1f".format(vis.packetsPerSecond)} pkt/s 전송 (${state.visualizerThrottleMs}ms)"
                        } else {
                            "Visualizer(0) 출력 믹스 → 무드등 실시간 보간"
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

        // Throttling + Latency compensation sliders
        GlassCard {
            SectionHeader(
                title = "BT 4.2 SPP 부하 · 싱크 보정",
                subtitle = "스톤 끊김 방지(120~200ms) 및 A2DP 오디오 지연 보정"
            )
            Spacer(modifier = Modifier.height(14.dp))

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

            Spacer(modifier = Modifier.height(12.dp))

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
        }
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
