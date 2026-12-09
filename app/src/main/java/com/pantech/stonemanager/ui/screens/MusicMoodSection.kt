package com.pantech.stonemanager.ui.screens

import androidx.compose.animation.animateColorAsState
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
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.pantech.stonemanager.StoneUiState
import com.pantech.stonemanager.bluetooth.ConnectionStatus
import com.pantech.stonemanager.data.AudioOutputMode
import com.pantech.stonemanager.permissions.PermissionSnapshot
import com.pantech.stonemanager.permissions.StonePermissions
import com.pantech.stonemanager.ui.components.GlassCard
import com.pantech.stonemanager.ui.components.PermissionWarningBanner
import com.pantech.stonemanager.ui.components.SectionHeader
import com.pantech.stonemanager.ui.theme.LocalStonePalette
import com.pantech.stonemanager.visualizer.MoodTransitionSpeed
import com.pantech.stonemanager.visualizer.TempoMood
import kotlin.math.roundToInt

/**
 * "음악 무드" tab: the music-mood link (tempo/energy colour matching) plus media transport
 * controls for whatever player is running (YouTube Music etc.).
 */
@Composable
fun MusicMoodSection(
    state: StoneUiState,
    permissions: PermissionSnapshot,
    onRequestAudioPermission: () -> Unit,
    onToggleMusicMood: () -> Unit,
    onToggleAutoMood: (Boolean) -> Unit,
    onMediaPrevious: () -> Unit,
    onMediaPlayPause: () -> Unit,
    onMediaNext: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalStonePalette.current
    val context = LocalContext.current
    val vis = state.visualizer
    val liveColor = Color(vis.currentRed, vis.currentGreen, vis.currentBlue)
    val animatedColor by animateColorAsState(
        targetValue = liveColor,
        animationSpec = tween(durationMillis = 900),
        label = "mood_live_color"
    )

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

        GlassCard(elevated = true) {
            SectionHeader(
                title = "음악 무드 연동",
                subtitle = when {
                    !vis.isRunning -> "곡의 템포와 분위기에 맞춰 무드등 색이 서서히 바뀝니다"
                    vis.isSilent -> "실행 중 · 음악을 재생하면 색이 따라옵니다"
                    vis.estimatedBpm > 0 -> "실행 중 · ${vis.mood.labelKo} · 약 ${vis.estimatedBpm} BPM · 자동 전환 ${vis.transitionSpeed.labelKo}"
                    else -> "실행 중 · ${vis.mood.labelKo} · 템포를 재는 중"
                },
                trailing = {
                    Button(
                        onClick = {
                            if (!permissions.recordAudioGranted) {
                                onRequestAudioPermission()
                            } else {
                                onToggleMusicMood()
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
            )

            if (vis.error != null) {
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = vis.error,
                    style = MaterialTheme.typography.bodyMedium,
                    color = palette.accentRed
                )
            }

            Spacer(modifier = Modifier.height(16.dp))

            // Live colour well: the same colour the STONE is showing right now.
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(86.dp)
                    .clip(RoundedCornerShape(20.dp))
                    .background(
                        Brush.horizontalGradient(
                            listOf(
                                animatedColor.copy(alpha = if (vis.isRunning) 0.92f else 0.28f),
                                animatedColor.copy(alpha = if (vis.isRunning) 0.45f else 0.12f),
                                palette.cardGlass.copy(alpha = 0.6f)
                            )
                        )
                    )
                    .border(1.dp, palette.hairlineBorder, RoundedCornerShape(20.dp))
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                contentAlignment = Alignment.CenterStart
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(
                        text = if (vis.isRunning) vis.mood.labelKo else "대기 중",
                        style = MaterialTheme.typography.titleMedium,
                        color = palette.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = if (vis.isRunning && !vis.isSilent && vis.estimatedBpm > 0) {
                            "약 ${vis.estimatedBpm} BPM · 자동 전환 ${vis.transitionSpeed.labelKo} · 현재 색 ${hexOf(vis.currentRed, vis.currentGreen, vis.currentBlue)}"
                        } else {
                            vis.mood.descriptionKo
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            MediaTransportRow(
                isPlaying = state.isMusicPlaying,
                onPrevious = onMediaPrevious,
                onPlayPause = onMediaPlayPause,
                onNext = onMediaNext
            )
        }

        // Highest-priority automation: the lamp follows the music by itself while charging.
        AutoMoodCard(
            state = state,
            onToggle = onToggleAutoMood
        )

        // Tempo → colour palette preview
        GlassCard {
            SectionHeader(
                title = "템포별 무드 색상",
                subtitle = "느린 곡은 따뜻하게, 빠른 곡은 강하게. 지금 곡의 무드가 테두리로 표시됩니다."
            )
            Spacer(modifier = Modifier.height(12.dp))
            TempoMood.entries.forEachIndexed { index, mood ->
                MoodPaletteRow(
                    mood = mood,
                    active = vis.isRunning && vis.mood == mood
                )
                if (index < TempoMood.entries.lastIndex) {
                    Spacer(modifier = Modifier.height(10.dp))
                }
            }
        }

        // Current reading
        GlassCard {
            SectionHeader(
                title = "지금 감지된 분위기",
                subtitle = when {
                    !vis.isRunning -> "연동을 시작하면 실시간으로 분석합니다"
                    vis.isSilent -> "음악이 들리지 않아 마지막 색을 유지하고 있습니다"
                    else -> "최근 몇 초의 저음·중저음(40~300Hz) 스펙트럼 변화로 박자를 잡고 템포를 추정합니다"
                }
            )
            Spacer(modifier = Modifier.height(14.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = vis.mood.labelKo,
                        style = MaterialTheme.typography.headlineMedium,
                        color = palette.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = vis.mood.descriptionKo,
                        style = MaterialTheme.typography.bodyMedium,
                        color = palette.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(modifier = Modifier.width(10.dp))
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = if (vis.estimatedBpm > 0) "≈ ${vis.estimatedBpm} BPM" else "BPM --",
                        style = MaterialTheme.typography.titleMedium,
                        color = palette.textPrimary
                    )
                    Text(
                        text = "에너지 ${(vis.energy * 100).roundToInt()}%",
                        style = MaterialTheme.typography.labelMedium,
                        color = palette.textTertiary
                    )
                }
            }
            Spacer(modifier = Modifier.height(12.dp))
            EnergyBar(
                energy = vis.energy,
                mood = vis.mood,
                active = vis.isRunning
            )
        }

        // Automatic transition speed: follows the tempo, no manual selection.
        GlassCard {
            SectionHeader(
                title = "자동 전환 속도",
                subtitle = if (vis.isRunning) {
                    "지금 자동 전환 · ${vis.transitionSpeed.labelKo} — 곡 템포에 맞춰 색이 바뀌는 속도가 정해집니다."
                } else {
                    "곡 템포에 맞춰 색이 바뀌는 속도가 저절로 정해집니다."
                }
            )
            Spacer(modifier = Modifier.height(12.dp))
            MoodTransitionSpeed.entries.forEachIndexed { index, speed ->
                TransitionRow(
                    speed = speed,
                    selected = vis.isRunning && vis.transitionSpeed == speed
                )
                if (index < MoodTransitionSpeed.entries.lastIndex) {
                    Spacer(modifier = Modifier.height(8.dp))
                }
            }
            Spacer(modifier = Modifier.height(12.dp))
            AudioOutputStatusLine(state = state)
        }
    }
}

@Composable
private fun AutoMoodCard(
    state: StoneUiState,
    onToggle: (Boolean) -> Unit
) {
    val palette = LocalStonePalette.current
    val connected = state.connectionStatus == ConnectionStatus.CONNECTED
    val (statusText, statusTint) = when {
        !state.autoMoodOnWirelessCharge ->
            "꺼짐 · 시작 버튼으로만 켜집니다" to palette.textTertiary
        state.isAutoMoodActive ->
            "자동 실행 중 · 무선충전 + 음악 재생을 감지해 음악 무드를 켰습니다" to palette.accentBlue
        !connected ->
            "스톤을 연결하면 무선충전 + 음악 재생 시 자동으로 켜집니다" to palette.textSecondary
        state.isWirelessCharging && state.isMusicPlaying ->
            "무선충전 감지됨 · 음악 재생 중 · 자동으로 바로 켭니다" to palette.accentAmber
        state.isWirelessCharging ->
            "무선충전 감지됨 · 음악 재생 시 자동 시작" to palette.accentAmber
        else ->
            "폰을 스톤 위에 올리고 음악을 틀면 자동 켜짐" to palette.textSecondary
    }

    GlassCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.weight(1f)
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(
                            if (state.isAutoMoodActive) palette.accentBlue.copy(alpha = 0.20f)
                            else palette.sliderTrack
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.BatteryChargingFull,
                        contentDescription = null,
                        tint = if (state.isAutoMoodActive) palette.accentBlue else palette.textSecondary
                    )
                }
                Column {
                    Text(
                        text = "무선충전 + 음악 재생 자동 실행",
                        style = MaterialTheme.typography.titleMedium,
                        color = palette.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "다른 무드등보다 먼저 음악 무드가 켜집니다",
                        style = MaterialTheme.typography.bodyMedium,
                        color = palette.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Switch(
                checked = state.autoMoodOnWirelessCharge,
                onCheckedChange = onToggle,
                colors = SwitchDefaults.colors(
                    checkedThumbColor = Color.White,
                    checkedTrackColor = palette.accentBlue
                )
            )
        }

        Spacer(modifier = Modifier.height(12.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(statusTint)
            )
            Text(
                text = statusText,
                style = MaterialTheme.typography.bodySmall,
                color = statusTint
            )
        }
        if (state.autoMoodOnWirelessCharge) {
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "충전에서 떼거나 음악이 4~5초간 멈추면 원래 조명(켜짐·색·밝기)으로 돌아갑니다. 중지 버튼을 누르면 그 충전·재생 동안은 다시 켜지지 않습니다.",
                style = MaterialTheme.typography.labelSmall,
                color = palette.textTertiary
            )
        }
    }
}

@Composable
private fun MediaTransportRow(
    isPlaying: Boolean,
    onPrevious: () -> Unit,
    onPlayPause: () -> Unit,
    onNext: () -> Unit
) {
    val palette = LocalStonePalette.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        TransportButton(
            icon = Icons.Rounded.SkipPrevious,
            description = "이전 곡",
            onClick = onPrevious,
            modifier = Modifier.weight(1f)
        )
        TransportButton(
            icon = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
            description = if (isPlaying) "일시정지" else "재생",
            onClick = onPlayPause,
            emphasized = true,
            accent = palette.accentBlue,
            modifier = Modifier.weight(1.25f)
        )
        TransportButton(
            icon = Icons.Rounded.SkipNext,
            description = "다음 곡",
            onClick = onNext,
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
private fun TransportButton(
    icon: ImageVector,
    description: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    emphasized: Boolean = false,
    accent: Color = Color.Transparent
) {
    val palette = LocalStonePalette.current
    val shape = RoundedCornerShape(18.dp)
    Row(
        modifier = modifier
            .height(if (emphasized) 60.dp else 52.dp)
            .clip(shape)
            .background(if (emphasized) accent.copy(alpha = 0.16f) else palette.sliderTrack.copy(alpha = 0.6f))
            .border(
                1.dp,
                if (emphasized) accent.copy(alpha = 0.5f) else palette.hairlineBorder,
                shape
            )
            .clickable(onClick = onClick),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = description,
            tint = if (emphasized) accent else palette.textPrimary,
            modifier = Modifier.size(if (emphasized) 30.dp else 26.dp)
        )
    }
}

@Composable
private fun MoodPaletteRow(
    mood: TempoMood,
    active: Boolean
) {
    val palette = LocalStonePalette.current
    val shape = RoundedCornerShape(16.dp)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(if (active) palette.accentBlue.copy(alpha = 0.10f) else palette.sliderTrack.copy(alpha = 0.45f))
            .border(
                1.dp,
                if (active) palette.accentBlue.copy(alpha = 0.5f) else palette.hairlineBorder,
                shape
            )
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "${mood.labelKo} · ${mood.tempoLabelKo}",
                    style = MaterialTheme.typography.titleSmall,
                    color = palette.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = mood.bpmHint,
                    style = MaterialTheme.typography.labelSmall,
                    color = palette.textTertiary,
                    maxLines = 1
                )
            }
            Text(
                text = mood.descriptionKo,
                style = MaterialTheme.typography.bodySmall,
                color = palette.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Spacer(modifier = Modifier.width(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            mood.palette.forEach { swatch ->
                Box(
                    modifier = Modifier
                        .size(18.dp)
                        .clip(CircleShape)
                        .background(Color(swatch.red, swatch.green, swatch.blue))
                        .border(0.5.dp, Color.White.copy(alpha = 0.25f), CircleShape)
                )
            }
        }
    }
}

@Composable
private fun EnergyBar(energy: Float, mood: TempoMood, active: Boolean) {
    val palette = LocalStonePalette.current
    val animated by animateFloatAsState(
        targetValue = if (active) energy.coerceIn(0f, 1f) else 0f,
        animationSpec = spring(stiffness = Spring.StiffnessLow),
        label = "mood_energy"
    )
    val gradient = mood.palette.map { Color(it.red, it.green, it.blue) }
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(10.dp)
            .clip(CircleShape)
            .background(palette.sliderTrack)
            .border(0.5.dp, palette.hairlineBorder, CircleShape)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth(animated)
                .height(10.dp)
                .clip(CircleShape)
                .background(Brush.horizontalGradient(gradient))
        )
    }
}

@Composable
private fun TransitionRow(
    speed: MoodTransitionSpeed,
    selected: Boolean
) {
    val palette = LocalStonePalette.current
    val shape = RoundedCornerShape(14.dp)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(if (selected) palette.accentBlue.copy(alpha = 0.12f) else palette.sliderTrack.copy(alpha = 0.5f))
            .border(1.dp, if (selected) palette.accentBlue.copy(alpha = 0.55f) else palette.hairlineBorder, shape)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = speed.labelKo,
                style = MaterialTheme.typography.titleSmall,
                color = palette.textPrimary,
                maxLines = 1
            )
            Text(
                text = speed.hintKo,
                style = MaterialTheme.typography.bodySmall,
                color = palette.textSecondary,
                maxLines = 2
            )
        }
        if (selected) {
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = "적용 중",
                style = MaterialTheme.typography.labelSmall,
                color = palette.accentBlue,
                maxLines = 1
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

private fun hexOf(r: Int, g: Int, b: Int): String =
    "#%02X%02X%02X".format(r.coerceIn(0, 255), g.coerceIn(0, 255), b.coerceIn(0, 255))
