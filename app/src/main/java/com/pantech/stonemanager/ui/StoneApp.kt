package com.pantech.stonemanager.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.BatteryFull
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.BluetoothConnected
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.Nfc
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.windowsizeclass.WindowSizeClass
import androidx.compose.material3.windowsizeclass.WindowWidthSizeClass
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.pantech.stonemanager.StoneManager
import com.pantech.stonemanager.StoneUiState
import com.pantech.stonemanager.bluetooth.ConnectionStatus
import com.pantech.stonemanager.data.AudioOutputMode
import com.pantech.stonemanager.permissions.PermissionSnapshot
import com.pantech.stonemanager.protocol.StonePowerState
import com.pantech.stonemanager.ui.components.DeviceConnectionSheet
import com.pantech.stonemanager.ui.components.GlassCard
import com.pantech.stonemanager.ui.components.StoneOrbPreview
import com.pantech.stonemanager.ui.components.TactilePillSlider
import com.pantech.stonemanager.ui.screens.DiagnosticsAndNfcSection
import com.pantech.stonemanager.ui.screens.MoodLampSection
import com.pantech.stonemanager.ui.screens.ScheduleSection
import com.pantech.stonemanager.ui.screens.VisualizerSection
import com.pantech.stonemanager.ui.theme.LocalStonePalette
import com.pantech.stonemanager.ui.theme.StoneTheme

private enum class StoneTab(
    val title: String,
    val icon: ImageVector
) {
    MOOD("무드등", Icons.Rounded.Lightbulb),
    VISUALIZER("비주얼라이저", Icons.Rounded.GraphicEq),
    SCHEDULE("알람 · 취침", Icons.Rounded.Alarm),
    DIAGNOSTICS("NFC · 진단", Icons.Rounded.Nfc)
}

@Composable
fun StoneApp(
    manager: StoneManager,
    windowSizeClass: WindowSizeClass,
    permissions: PermissionSnapshot,
    onRequestPermissions: () -> Unit,
    onPickRingtone: () -> Unit
) {
    val state by manager.state.collectAsState()
    var selectedTab by rememberSaveable { mutableStateOf(StoneTab.MOOD) }
    var showConnectionSheet by rememberSaveable { mutableStateOf(false) }

    StoneTheme(themePreference = state.themePreference) {
        val palette = LocalStonePalette.current
        val visRunning = state.visualizer.isRunning

        val activeRed = if (visRunning) state.visualizer.currentRed else state.lampRed
        val activeGreen = if (visRunning) state.visualizer.currentGreen else state.lampGreen
        val activeBlue = if (visRunning) state.visualizer.currentBlue else state.lampBlue
        val activeBrightness = if (visRunning) state.visualizer.currentBrightness else state.lampBrightness
        val isLit = state.lampOn || visRunning

        val ambientColorTarget = if (isLit) {
            Color(activeRed, activeGreen, activeBlue).copy(
                alpha = ((activeBrightness / 100f) * if (palette.isDark) 0.28f else 0.16f).coerceIn(0.05f, 0.30f)
            )
        } else {
            palette.accentBlue.copy(alpha = if (palette.isDark) 0.08f else 0.05f)
        }
        val ambientColor by animateColorAsState(
            targetValue = ambientColorTarget,
            animationSpec = spring(stiffness = Spring.StiffnessLow),
            label = "ambient_glow"
        )

        val isTwoPane = windowSizeClass.widthSizeClass != WindowWidthSizeClass.Compact

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(palette.canvas)
        ) {
            // Subtle Apple-style ambient radial glow matching Stone's live lamp color
            Canvas(modifier = Modifier.fillMaxSize()) {
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(ambientColor, Color.Transparent),
                        center = Offset(
                            x = if (isTwoPane) size.width * 0.24f else size.width * 0.5f,
                            y = size.height * 0.18f
                        ),
                        radius = size.maxDimension * 0.72f
                    )
                )
            }

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .windowInsetsPadding(WindowInsets.safeDrawing)
                    .padding(horizontal = if (isTwoPane) 24.dp else 14.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                TopHeaderBar(
                    state = state,
                    permissions = permissions,
                    onOpenConnectionSheet = { showConnectionSheet = true },
                    onDismissError = { manager.clearError() }
                )

                if (isTwoPane) {
                    TwoPaneContent(
                        state = state,
                        permissions = permissions,
                        selectedTab = selectedTab,
                        activeRed = activeRed,
                        activeGreen = activeGreen,
                        activeBlue = activeBlue,
                        activeBrightness = activeBrightness,
                        isLit = isLit,
                        onSelectTab = { selectedTab = it },
                        onOpenConnectionSheet = { showConnectionSheet = true },
                        onRequestPermissions = onRequestPermissions,
                        onPickRingtone = onPickRingtone,
                        manager = manager
                    )
                } else {
                    CompactContent(
                        state = state,
                        permissions = permissions,
                        selectedTab = selectedTab,
                        activeRed = activeRed,
                        activeGreen = activeGreen,
                        activeBlue = activeBlue,
                        activeBrightness = activeBrightness,
                        isLit = isLit,
                        onSelectTab = { selectedTab = it },
                        onRequestPermissions = onRequestPermissions,
                        onPickRingtone = onPickRingtone,
                        manager = manager
                    )
                }
            }

            if (showConnectionSheet) {
                DeviceConnectionSheet(
                    state = state,
                    permissions = permissions,
                    onDismiss = { showConnectionSheet = false },
                    onRequestPermissions = onRequestPermissions,
                    onRefreshDevices = { manager.refreshDevices() },
                    onToggleScan = {
                        if (state.isScanning) manager.stopScan() else manager.startScan()
                    },
                    onConnect = { address ->
                        manager.connect(address)
                    },
                    onDisconnect = { manager.disconnect() },
                    onUpdateAudioOutputMode = { mode -> manager.setAudioOutputMode(mode) },
                    onRetryA2dp = { manager.retryA2dpConnection() }
                )
            }
        }
    }
}

@Composable
private fun TopHeaderBar(
    state: StoneUiState,
    permissions: PermissionSnapshot,
    onOpenConnectionSheet: () -> Unit,
    onDismissError: () -> Unit
) {
    val palette = LocalStonePalette.current

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "SKY STONE",
                    style = MaterialTheme.typography.titleLarge,
                    color = palette.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = when (state.connectionStatus) {
                        ConnectionStatus.CONNECTED -> "${state.deviceName} · ${state.activeTransport.label}"
                        ConnectionStatus.CONNECTING -> "블루투스 연결 시도 중…"
                        ConnectionStatus.ERROR -> "연결 오류"
                        ConnectionStatus.DISCONNECTED -> "연결되지 않음 · 탭하여 스톤 선택"
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = palette.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Spacer(modifier = Modifier.width(8.dp))

            val statusColor = when (state.connectionStatus) {
                ConnectionStatus.CONNECTED -> palette.accentGreen
                ConnectionStatus.CONNECTING -> palette.accentAmber
                ConnectionStatus.ERROR -> palette.accentRed
                ConnectionStatus.DISCONNECTED -> palette.accentBlue
            }

            Row(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(palette.cardGlassElevated)
                    .border(1.dp, palette.hairlineBorder, CircleShape)
                    .clickable(onClick = onOpenConnectionSheet)
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = if (state.connectionStatus == ConnectionStatus.CONNECTED) {
                        Icons.Rounded.BluetoothConnected
                    } else {
                        Icons.Rounded.Bluetooth
                    },
                    contentDescription = "연결 설정",
                    tint = statusColor,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = when (state.connectionStatus) {
                        ConnectionStatus.CONNECTED -> "연결됨"
                        ConnectionStatus.CONNECTING -> "연결 중"
                        ConnectionStatus.ERROR -> "재연결"
                        ConnectionStatus.DISCONNECTED -> "기기 연결"
                    },
                    style = MaterialTheme.typography.labelLarge,
                    color = palette.textPrimary,
                    maxLines = 1
                )
                if (!permissions.allCriticalGranted) {
                    Box(
                        modifier = Modifier
                            .size(7.dp)
                            .clip(CircleShape)
                            .background(palette.accentAmber)
                    )
                }
            }
        }

        if (state.errorMessage != null) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(palette.accentRed.copy(alpha = 0.16f))
                    .border(1.dp, palette.accentRed.copy(alpha = 0.4f), RoundedCornerShape(14.dp))
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = state.errorMessage,
                    style = MaterialTheme.typography.bodyMedium,
                    color = palette.textPrimary,
                    modifier = Modifier.weight(1f),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                IconButton(onClick = onDismissError, modifier = Modifier.size(28.dp)) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "닫기",
                        tint = palette.textPrimary,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun CompactContent(
    state: StoneUiState,
    permissions: PermissionSnapshot,
    selectedTab: StoneTab,
    activeRed: Int,
    activeGreen: Int,
    activeBlue: Int,
    activeBrightness: Int,
    isLit: Boolean,
    onSelectTab: (StoneTab) -> Unit,
    onRequestPermissions: () -> Unit,
    onPickRingtone: () -> Unit,
    manager: StoneManager
) {
    val palette = LocalStonePalette.current
    val lampColor = Color(activeRed, activeGreen, activeBlue)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Compact Hero: Live Stone Preview + Telemetry + Volume slider
        GlassCard(elevated = true, contentPadding = 14.dp) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                StoneOrbPreview(
                    lampOn = isLit,
                    brightness = activeBrightness,
                    pattern = state.lampPattern,
                    red = activeRed,
                    green = activeGreen,
                    blue = activeBlue,
                    isBeat = state.visualizer.isBeat,
                    size = 104.dp,
                    onTogglePower = { manager.setLampPower(!state.lampOn) }
                )

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        StatusChip(
                            icon = if (state.powerState == StonePowerState.CHARGING) {
                                Icons.Rounded.BatteryChargingFull
                            } else {
                                Icons.Rounded.BatteryFull
                            },
                            text = state.batteryPercentEstimate?.let { "${it}%" } ?: "--%",
                            tint = if (state.powerState == StonePowerState.CHARGING) palette.accentGreen else palette.textSecondary
                        )

                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(12.dp))
                                .background(
                                    if (state.lampOn) lampColor.copy(alpha = 0.22f)
                                    else palette.sliderTrack
                                )
                                .border(
                                    1.dp,
                                    if (state.lampOn) lampColor.copy(alpha = 0.6f) else palette.hairlineBorder,
                                    RoundedCornerShape(12.dp)
                                )
                                .clickable { manager.setLampPower(!state.lampOn) }
                                .padding(horizontal = 10.dp, vertical = 6.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.PowerSettingsNew,
                                    contentDescription = "램프 전원",
                                    tint = if (state.lampOn) lampColor else palette.textSecondary,
                                    modifier = Modifier.size(14.dp)
                                )
                                Text(
                                    text = if (state.lampOn) "ON" else "OFF",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = palette.textPrimary
                                )
                            }
                        }
                    }

                    Text(
                        text = state.powerState.labelKo,
                        style = MaterialTheme.typography.bodyMedium,
                        color = palette.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )

                    Text(
                        text = if (state.visualizer.isRunning) {
                            "비트 연동 중 (${"%.1f".format(state.visualizer.packetsPerSecond)} Hz)"
                        } else {
                            "${state.lampPattern.labelKo} · 밝기 ${state.lampBrightness}%"
                        },
                        style = MaterialTheme.typography.labelMedium,
                        color = palette.textTertiary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            TactilePillSlider(
                value = state.volume,
                range = 0..30,
                label = "스톤 볼륨",
                valueText = "${state.volume} / 30",
                icon = Icons.Rounded.VolumeUp,
                accentColor = palette.accentBlue,
                onValueChange = { manager.setVolume(it, commitToDevice = false) },
                onValueChangeFinished = { manager.setVolume(it, commitToDevice = true) }
            )
        }

        // Scrollable Apple-style pill tabs (handles Fold5 cover width cleanly)
        TabPillStrip(
            selectedTab = selectedTab,
            onSelectTab = onSelectTab
        )

        // Active Tab Body
        ActiveTabBody(
            selectedTab = selectedTab,
            state = state,
            permissions = permissions,
            onRequestPermissions = onRequestPermissions,
            onPickRingtone = onPickRingtone,
            manager = manager
        )

        Spacer(modifier = Modifier.height(12.dp))
    }
}

@Composable
private fun TwoPaneContent(
    state: StoneUiState,
    permissions: PermissionSnapshot,
    selectedTab: StoneTab,
    activeRed: Int,
    activeGreen: Int,
    activeBlue: Int,
    activeBrightness: Int,
    isLit: Boolean,
    onSelectTab: (StoneTab) -> Unit,
    onOpenConnectionSheet: () -> Unit,
    onRequestPermissions: () -> Unit,
    onPickRingtone: () -> Unit,
    manager: StoneManager
) {
    val palette = LocalStonePalette.current
    val lampColor = Color(activeRed, activeGreen, activeBlue)

    Row(
        modifier = Modifier.fillMaxSize(),
        horizontalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        // Left Pane: Sculptural Stone Orb Preview, Quick Power/Telemetry, Dual Tactile Sliders
        Column(
            modifier = Modifier
                .weight(0.43f)
                .fillMaxHeight()
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            GlassCard(elevated = true, contentPadding = 20.dp) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    StoneOrbPreview(
                        lampOn = isLit,
                        brightness = activeBrightness,
                        pattern = state.lampPattern,
                        red = activeRed,
                        green = activeGreen,
                        blue = activeBlue,
                        isBeat = state.visualizer.isBeat,
                        size = 196.dp,
                        onTogglePower = { manager.setLampPower(!state.lampOn) }
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        StatusChip(
                            icon = if (state.powerState == StonePowerState.CHARGING) {
                                Icons.Rounded.BatteryChargingFull
                            } else {
                                Icons.Rounded.BatteryFull
                            },
                            text = buildString {
                                append(state.batteryPercentEstimate?.let { "$it%" } ?: "--%")
                                append(" · ")
                                append(state.powerState.labelKo)
                            },
                            tint = if (state.powerState == StonePowerState.CHARGING) palette.accentGreen else palette.textSecondary
                        )

                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(14.dp))
                                .background(
                                    if (state.lampOn) lampColor.copy(alpha = 0.22f)
                                    else palette.sliderTrack
                                )
                                .border(
                                    1.dp,
                                    if (state.lampOn) lampColor.copy(alpha = 0.65f) else palette.hairlineBorder,
                                    RoundedCornerShape(14.dp)
                                )
                                .clickable { manager.setLampPower(!state.lampOn) }
                                .padding(horizontal = 12.dp, vertical = 8.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.PowerSettingsNew,
                                    contentDescription = null,
                                    tint = if (state.lampOn) lampColor else palette.textSecondary,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = if (state.lampOn) "무드등 ON" else "무드등 OFF",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = palette.textPrimary
                                )
                            }
                        }
                    }

                    TactilePillSlider(
                        value = state.lampBrightness,
                        range = 1..100,
                        label = "밝기",
                        valueText = "${state.lampBrightness}%",
                        icon = Icons.Rounded.Lightbulb,
                        accentColor = lampColor,
                        onValueChange = { manager.setLampBrightness(it, commitToDevice = false) },
                        onValueChangeFinished = { manager.setLampBrightness(it, commitToDevice = true) }
                    )

                    TactilePillSlider(
                        value = state.volume,
                        range = 0..30,
                        label = "볼륨",
                        valueText = "${state.volume} / 30",
                        icon = Icons.Rounded.VolumeUp,
                        accentColor = palette.accentBlue,
                        onValueChange = { manager.setVolume(it, commitToDevice = false) },
                        onValueChangeFinished = { manager.setVolume(it, commitToDevice = true) }
                    )

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .clickable(onClick = onOpenConnectionSheet)
                            .padding(vertical = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = when {
                                state.audioOutputMode == AudioOutputMode.LAMP_ONLY ->
                                    "무드등·충전 전용 (음악은 다른 기기)"
                                state.isA2dpConnected -> "A2DP 오디오 연결됨"
                                state.isA2dpConnecting -> "A2DP 연결 중…"
                                else -> "A2DP 오디오 대기"
                            },
                            style = MaterialTheme.typography.labelMedium,
                            color = when {
                                state.audioOutputMode == AudioOutputMode.LAMP_ONLY -> palette.textSecondary
                                state.isA2dpConnected -> palette.accentGreen
                                else -> palette.textTertiary
                            }
                        )
                        Text(
                            text = "휠 카운트 ${state.wheelCount}",
                            style = MaterialTheme.typography.labelMedium,
                            color = palette.textTertiary
                        )
                    }
                }
            }
        }

        // Right Pane: Segmented Navigation + Control Surface
        Column(
            modifier = Modifier
                .weight(0.57f)
                .fillMaxHeight(),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            TabPillStrip(
                selectedTab = selectedTab,
                onSelectTab = onSelectTab
            )

            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                ActiveTabBody(
                    selectedTab = selectedTab,
                    state = state,
                    permissions = permissions,
                    onRequestPermissions = onRequestPermissions,
                    onPickRingtone = onPickRingtone,
                    manager = manager
                )
                Spacer(modifier = Modifier.height(12.dp))
            }
        }
    }
}

@Composable
private fun TabPillStrip(
    selectedTab: StoneTab,
    onSelectTab: (StoneTab) -> Unit
) {
    val palette = LocalStonePalette.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .clip(RoundedCornerShape(18.dp))
            .background(palette.cardGlass)
            .border(1.dp, palette.hairlineBorder, RoundedCornerShape(18.dp))
            .padding(5.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        StoneTab.entries.forEach { tab ->
            val selected = tab == selectedTab
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(14.dp))
                    .background(if (selected) palette.cardGlassElevated else Color.Transparent)
                    .then(
                        if (selected) Modifier.border(1.dp, palette.hairlineBorder, RoundedCornerShape(14.dp))
                        else Modifier
                    )
                    .clickable { onSelectTab(tab) }
                    .padding(horizontal = 14.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = tab.icon,
                    contentDescription = null,
                    tint = if (selected) palette.accentBlue else palette.textSecondary,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = tab.title,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                    color = if (selected) palette.textPrimary else palette.textSecondary,
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
private fun ActiveTabBody(
    selectedTab: StoneTab,
    state: StoneUiState,
    permissions: PermissionSnapshot,
    onRequestPermissions: () -> Unit,
    onPickRingtone: () -> Unit,
    manager: StoneManager
) {
    AnimatedContent(
        targetState = selectedTab,
        transitionSpec = { fadeIn() togetherWith fadeOut() },
        label = "tab_content"
    ) { tab ->
        when (tab) {
            StoneTab.MOOD -> MoodLampSection(
                state = state,
                onPowerToggle = { manager.setLampPower(it) },
                onBrightnessChange = { v, commit -> manager.setLampBrightness(v, commit) },
                onPatternSelect = { manager.setLampPattern(it) },
                onColorChange = { r, g, b, commit -> manager.setLampColor(r, g, b, forceImmediate = commit) }
            )

            StoneTab.VISUALIZER -> VisualizerSection(
                state = state,
                permissions = permissions,
                onRequestAudioPermission = onRequestPermissions,
                onToggleVisualizer = {
                    if (state.visualizer.isRunning) manager.stopVisualizer()
                    else manager.startVisualizer()
                },
                onUpdateConfig = { throttle, latency, sensitivity ->
                    manager.updateVisualizerConfig(throttle, latency, sensitivity)
                },
                onSelectMode = { mode -> manager.updateVisualizerMode(mode) }
            )

            StoneTab.SCHEDULE -> ScheduleSection(
                state = state,
                permissions = permissions,
                onUpdateAlarm = { enabled, hour, minute, fadeSec, targetBright, uri ->
                    manager.updateAlarmConfig(enabled, hour, minute, fadeSec, targetBright, uri)
                },
                onPickRingtone = onPickRingtone,
                onTestAlarm = { manager.triggerAlarmSequence() },
                onDismissAlarm = { manager.dismissAlarm() },
                onUpdateSleepConfig = { mins, fadeSec, autoDisconnect ->
                    manager.updateSleepConfig(mins, fadeSec, autoDisconnect)
                },
                onStartSleep = { manager.startSleepTimer() },
                onCancelSleep = { manager.cancelSleepTimer() }
            )

            StoneTab.DIAGNOSTICS -> DiagnosticsAndNfcSection(
                state = state,
                onUpdateNfcConfig = { enabled, light, sound ->
                    manager.updateNfcConfig(enabled, light, sound)
                },
                onTestWelcome = { manager.testWelcomeEffect(it) },
                onRefreshTelemetry = { manager.refreshStatus() },
                onProbeAllHiddenGaia = { manager.probeAllHiddenGaiaFeatures() },
                onSetCsrEqPreset = { manager.setCsrEqPreset(it) },
                onToggleCsrBassBoost = { manager.toggleCsrBassBoost(it) },
                onToggleCsr3d = { manager.toggleCsr3dEnhancement(it) },
                onToggleCsrLed = { manager.toggleCsrLedControl(it) },
                onSelectTheme = { manager.setThemePreference(it) }
            )
        }
    }
}

@Composable
private fun StatusChip(
    icon: ImageVector,
    text: String,
    tint: Color
) {
    val palette = LocalStonePalette.current
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .background(palette.sliderTrack)
            .padding(horizontal = 9.dp, vertical = 5.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(15.dp)
        )
        Text(
            text = text,
            style = MaterialTheme.typography.labelMedium,
            color = palette.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
