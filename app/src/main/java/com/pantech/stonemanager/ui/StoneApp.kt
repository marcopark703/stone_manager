package com.pantech.stonemanager.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.NightsStay
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material.icons.rounded.Speaker
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.windowsizeclass.WindowSizeClass
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pantech.stonemanager.R
import com.pantech.stonemanager.StoneManager
import com.pantech.stonemanager.StoneUiState
import com.pantech.stonemanager.bluetooth.ConnectionStatus
import com.pantech.stonemanager.permissions.PermissionSnapshot
import com.pantech.stonemanager.ui.components.BrassPillSwitch
import com.pantech.stonemanager.ui.components.DeviceConnectionSheet
import com.pantech.stonemanager.ui.components.PhoneBatteryState
import com.pantech.stonemanager.ui.components.TactileKnobSlider
import com.pantech.stonemanager.ui.components.rememberPhoneBatteryState
import com.pantech.stonemanager.ui.screens.DiagnosticsAndNfcSection
import com.pantech.stonemanager.ui.screens.MoodLampSection
import com.pantech.stonemanager.ui.screens.ScheduleSection
import com.pantech.stonemanager.ui.theme.LocalStonePalette
import com.pantech.stonemanager.ui.theme.StoneTheme
import kotlinx.coroutines.launch
import kotlin.math.ceil

private enum class StoneTab(
    val label: String,
    val icon: ImageVector
) {
    CONTROL("제어", Icons.Rounded.Tune),
    AMBIENT("조명", Icons.Rounded.Lightbulb),
    TIMER("타이머", Icons.Rounded.Timer),
    DEVICE("기기", Icons.Rounded.Speaker)
}

private val ShellMaxWidth = 520.dp

/**
 * STONE Manager v2.1.0 — the final web app (`novabossa/stone/index.html`, v1.5) ported onto the
 * native app: paper palette, 4 fixed bottom tabs (제어 · 조명 · 타이머 · 기기), brass-knob sliders,
 * a live HSV wheel, and the APK-only wireless-charging capsule on the STONE photo.
 *
 * Everything underneath is unchanged: StoneBluetoothClient, StoneNfcHandler, StoneService and the
 * AlarmManager wake alarm stay wired exactly as before.
 */
@Composable
fun StoneApp(
    manager: StoneManager,
    windowSizeClass: WindowSizeClass,
    permissions: PermissionSnapshot,
    onRequestPermissions: () -> Unit,
    onPickRingtone: () -> Unit,
    onUserDisconnect: () -> Unit = { manager.disconnect() }
) {
    val state by manager.state.collectAsState()
    val phoneBattery = rememberPhoneBatteryState()
    // The pager owns the selected tab, so a swipe and a bottom-tab tap always agree.
    val pagerState = rememberPagerState(pageCount = { StoneTab.entries.size })
    val scope = rememberCoroutineScope()
    var showConnectionSheet by rememberSaveable { mutableStateOf(false) }

    StoneTheme(themePreference = state.themePreference) {
        val palette = LocalStonePalette.current
        val lampColor = Color(state.lampRed, state.lampGreen, state.lampBlue)

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(palette.paper)
        ) {
            // Soft lamp wash behind the top of the page, like the web body radial-gradient.
            Canvas(modifier = Modifier.fillMaxSize()) {
                drawRect(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            lampColor.copy(alpha = if (state.lampOn) 0.14f else 0.05f),
                            Color.Transparent
                        ),
                        center = Offset(size.width * 0.5f, size.height * 0.08f),
                        radius = size.width * 0.95f
                    )
                )
            }

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .windowInsetsPadding(WindowInsets.safeDrawing)
            ) {
                // Centred 520dp shell (matches the web .shell max-width)
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .align(Alignment.CenterHorizontally)
                        .widthIn(max = ShellMaxWidth)
                        .fillMaxWidth()
                ) {
                    TopHeaderBar(
                        state = state,
                        onOpenConnectionSheet = { showConnectionSheet = true },
                        onDismissError = { manager.clearError() },
                        onTogglePower = { manager.setLampPower(!state.lampOn) }
                    )

                    HorizontalPager(
                        state = pagerState,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                        key = { page -> StoneTab.entries[page].name }
                    ) { page ->
                        when (StoneTab.entries[page]) {
                            StoneTab.CONTROL -> HomeTab(
                                state = state,
                                phoneBattery = phoneBattery,
                                onBrightnessChange = { value, finished ->
                                    if (!finished) {
                                        manager.setLampBrightness(value, commitToDevice = false)
                                    } else if (!manager.state.value.lampOn) {
                                        // Like the web app: touching the brightness slider wakes the lamp.
                                        manager.setLampBrightness(value, commitToDevice = false)
                                        manager.setLampPower(true)
                                    } else {
                                        manager.setLampBrightness(value, commitToDevice = true)
                                    }
                                },
                                onVolumeChange = { value, finished ->
                                    manager.setVolume(value, commitToDevice = finished)
                                },
                                onSleepToggle = { on ->
                                    if (on) manager.startSleepTimer() else manager.cancelSleepTimer()
                                },
                                onWakeToggle = { on ->
                                    val cur = manager.state.value
                                    manager.updateAlarmConfig(
                                        enabled = on,
                                        hour = cur.alarmHour,
                                        minute = cur.alarmMinute,
                                        fadeSeconds = cur.alarmFadeSeconds,
                                        targetBrightness = cur.alarmTargetBrightness,
                                        ringtoneUri = cur.alarmRingtoneUri
                                    )
                                },
                                onOpenTimers = {
                                    scope.launch { pagerState.animateScrollToPage(StoneTab.TIMER.ordinal) }
                                }
                            )

                            StoneTab.AMBIENT -> TabPageColumn {
                                MoodLampSection(
                                    state = state,
                                    onPatternSelect = { manager.setLampPattern(it) },
                                    onColorChange = { r, g, b, commit ->
                                        manager.setLampColor(r, g, b, forceImmediate = commit)
                                    }
                                )
                            }

                            StoneTab.TIMER -> TabPageColumn {
                                ScheduleSection(
                                    state = state,
                                    permissions = permissions,
                                    onUpdateAlarm = { enabled, hour, minute, fadeSec, targetBright, uri ->
                                        manager.updateAlarmConfig(enabled, hour, minute, fadeSec, targetBright, uri)
                                    },
                                    onPickRingtone = onPickRingtone,
                                    onDismissAlarm = { manager.dismissAlarm() },
                                    onUpdateSleepConfig = { mins, fadeSec, autoDisconnect ->
                                        manager.updateSleepConfig(mins, fadeSec, autoDisconnect)
                                    },
                                    onStartSleep = { manager.startSleepTimer() },
                                    onCancelSleep = { manager.cancelSleepTimer() }
                                )
                            }

                            StoneTab.DEVICE -> TabPageColumn {
                                DiagnosticsAndNfcSection(
                                    state = state,
                                    phoneBattery = phoneBattery,
                                    onUpdateNfcConfig = { enabled, light, sound ->
                                        manager.updateNfcConfig(enabled, light, sound)
                                    },
                                    onTestWelcome = { manager.testWelcomeEffect(it) },
                                    onTestAlert = { manager.testAlertEffect(it) },
                                    onRefreshTelemetry = { manager.refreshStatus() },
                                    onOpenConnection = { showConnectionSheet = true },
                                    onDisconnect = onUserDisconnect
                                )
                            }
                        }
                    }
                }

                BottomTabBar(
                    selectedIndex = pagerState.currentPage,
                    onSelect = { index ->
                        scope.launch { pagerState.animateScrollToPage(index) }
                    }
                )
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
                    onConnect = { address -> manager.connect(address) },
                    onDisconnect = onUserDisconnect,
                    onUpdateAudioOutputMode = { mode -> manager.setAudioOutputMode(mode) },
                    onRetryA2dp = { manager.retryA2dpConnection() }
                )
            }
        }
    }
}

/** Scrollable page body shared by the 조명 / 타이머 / 기기 tabs. */
@Composable
private fun TabPageColumn(content: @Composable () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        content()
    }
}

@Composable
private fun TopHeaderBar(
    state: StoneUiState,
    onOpenConnectionSheet: () -> Unit,
    onDismissError: () -> Unit,
    onTogglePower: () -> Unit
) {
    val palette = LocalStonePalette.current
    val statusDotColor = when (state.connectionStatus) {
        ConnectionStatus.CONNECTED -> palette.ok
        ConnectionStatus.CONNECTING -> palette.brass
        ConnectionStatus.ERROR -> palette.bad
        ConnectionStatus.DISCONNECTED -> palette.ink.copy(alpha = 0.28f)
    }
    val statusLabel = when (state.connectionStatus) {
        ConnectionStatus.CONNECTED -> "스톤 연결됨"
        ConnectionStatus.CONNECTING -> "스톤 연결 중..."
        ConnectionStatus.ERROR -> "연결 오류"
        ConnectionStatus.DISCONNECTED -> "연결 안 됨"
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 18.dp, end = 18.dp, top = 6.dp, bottom = 10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "STONE",
                    fontSize = 21.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 2.5.sp,
                    color = palette.ink,
                    maxLines = 1
                )
                Spacer(modifier = Modifier.height(4.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(6.5.dp)
                            .clip(CircleShape)
                            .background(statusDotColor)
                    )
                    Text(
                        text = statusLabel,
                        fontSize = 11.5.sp,
                        color = palette.muted,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ConnectPill(
                    connectionStatus = state.connectionStatus,
                    onClick = onOpenConnectionSheet
                )
                PowerButton(
                    isOn = state.lampOn,
                    onClick = onTogglePower
                )
            }
        }

        if (state.errorMessage != null) {
            ErrorNotice(message = state.errorMessage, onDismiss = onDismissError)
        }
    }
}

@Composable
private fun ConnectPill(
    connectionStatus: ConnectionStatus,
    onClick: () -> Unit
) {
    val palette = LocalStonePalette.current
    val connected = connectionStatus == ConnectionStatus.CONNECTED
    val connecting = connectionStatus == ConnectionStatus.CONNECTING
    val shape = RoundedCornerShape(50)
    Box(
        modifier = Modifier
            .height(36.dp)
            .clip(shape)
            .background(if (connected) palette.ok.copy(alpha = 0.10f) else palette.card)
            .border(1.dp, if (connected) palette.ok else palette.ink.copy(alpha = 0.28f), shape)
            .clickable(enabled = !connecting, onClick = onClick)
            .padding(horizontal = 13.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = when {
                connected -> "연결됨"
                connecting -> "연결 중"
                else -> "연결하기"
            },
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            color = if (connected) Color(0xFF365038) else palette.ink,
            maxLines = 1,
            softWrap = false
        )
    }
}

@Composable
private fun PowerButton(
    isOn: Boolean,
    onClick: () -> Unit
) {
    val palette = LocalStonePalette.current
    Box(
        modifier = Modifier
            .size(40.dp)
            .clip(CircleShape)
            .background(if (isOn) palette.ink else palette.card)
            .border(1.3.dp, if (isOn) palette.ink else palette.ink.copy(alpha = 0.28f), CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = Icons.Rounded.PowerSettingsNew,
            contentDescription = if (isOn) "무드등 끄기" else "무드등 켜기",
            tint = if (isOn) Color(0xFFF4D899) else palette.muted,
            modifier = Modifier.size(18.dp)
        )
    }
}

@Composable
private fun ErrorNotice(
    message: String,
    onDismiss: () -> Unit
) {
    val palette = LocalStonePalette.current
    val shape = RoundedCornerShape(12.dp)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(Color(0xFFF9EAE8))
            .border(1.dp, palette.bad.copy(alpha = 0.45f), shape)
            .padding(start = 14.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = message,
            fontSize = 12.sp,
            color = Color(0xFF7B2D26),
            modifier = Modifier.weight(1f),
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
        IconButton(onClick = onDismiss, modifier = Modifier.size(32.dp)) {
            Icon(
                imageVector = Icons.Rounded.Close,
                contentDescription = "닫기",
                tint = Color(0xFF7B2D26),
                modifier = Modifier.size(16.dp)
            )
        }
    }
}

@Composable
private fun BottomTabBar(
    selectedIndex: Int,
    onSelect: (Int) -> Unit
) {
    val palette = LocalStonePalette.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(palette.paper.copy(alpha = 0.96f))
    ) {
        HorizontalDivider(color = palette.border, thickness = 1.dp)
        Row(
            modifier = Modifier
                .align(Alignment.CenterHorizontally)
                .widthIn(max = ShellMaxWidth)
                .fillMaxWidth()
                .height(66.dp)
                .selectableGroup()
        ) {
            StoneTab.entries.forEachIndexed { index, tab ->
                val selected = index == selectedIndex
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .selectable(
                            selected = selected,
                            role = Role.Tab,
                            onClick = { onSelect(index) }
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = tab.icon,
                            contentDescription = null,
                            tint = if (selected) palette.deepSage else palette.muted,
                            modifier = Modifier.size(21.dp)
                        )
                        Text(
                            text = tab.label,
                            fontSize = 11.sp,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                            color = if (selected) palette.deepSage else palette.muted,
                            maxLines = 1
                        )
                    }
                    if (selected) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopCenter)
                                .padding(top = 5.dp)
                                .size(5.dp)
                                .clip(CircleShape)
                                .background(palette.sage)
                        )
                    }
                }
            }
        }
    }
}

/**
 * 제어 (Home) tab — the Muji-quiet page: the real SL-100 photo with the wireless-charging capsule
 * floating over its top pad, the brass-knob brightness / volume sliders, and the compact 수면 디밍 /
 * 일출 기상 cards whose pill switches toggle the timers directly.
 */
@Composable
private fun HomeTab(
    state: StoneUiState,
    phoneBattery: PhoneBatteryState,
    onBrightnessChange: (Int, Boolean) -> Unit,
    onVolumeChange: (Int, Boolean) -> Unit,
    onSleepToggle: (Boolean) -> Unit,
    onWakeToggle: (Boolean) -> Unit,
    onOpenTimers: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalStonePalette.current

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        // ── Hero: real STONE photo + wireless charging capsule ──
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            BoxWithConstraints(
                modifier = Modifier.fillMaxWidth(),
                contentAlignment = Alignment.Center
            ) {
                val stageWidth = minOf(240.dp, maxWidth * 0.68f)
                val imageHeight = stageWidth * (441f / 640f)
                val stageHeight = imageHeight + 34.dp + 22.dp
                Box(modifier = Modifier.size(stageWidth, stageHeight)) {
                    val lampColor = Color(state.lampRed, state.lampGreen, state.lampBlue)
                    // Lamp glow under the stone
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(bottom = 6.dp)
                            .size(width = stageWidth * 0.79f, height = 110.dp)
                            .background(
                                brush = Brush.radialGradient(
                                    colors = if (state.lampOn) {
                                        listOf(
                                            lampColor.copy(alpha = 0.50f),
                                            lampColor.copy(alpha = 0.13f),
                                            Color.Transparent
                                        )
                                    } else {
                                        listOf(
                                            lampColor.copy(alpha = 0.04f),
                                            lampColor.copy(alpha = 0.01f),
                                            Color.Transparent
                                        )
                                    }
                                ),
                                shape = CircleShape
                            )
                    )
                    // Real SL-100 photo
                    Image(
                        painter = painterResource(R.drawable.stone_speaker),
                        contentDescription = "팬택 스카이 스톤 SL-100",
                        contentScale = ContentScale.Fit,
                        colorFilter = if (state.lampOn) {
                            null
                        } else {
                            ColorFilter.colorMatrix(
                                ColorMatrix().apply { setToSaturation(0.55f) }
                            )
                        },
                        modifier = Modifier
                            .align(Alignment.Center)
                            .fillMaxWidth()
                            .padding(top = 34.dp, bottom = 22.dp)
                            .alpha(if (state.lampOn) 1f else 0.62f)
                    )
                    // Wireless-charging capsule. It is an absolute overlay inside the photo Box and
                    // only composed while the phone charges on a wireless pad, so showing or
                    // hiding it causes 0px of layout shift (wired charging keeps it hidden).
                    phoneBattery.wirelessBadgeText?.let { badge ->
                        ChargeBadge(
                            text = badge,
                            modifier = Modifier
                                .align(Alignment.TopCenter)
                                .padding(top = 4.dp)
                        )
                    }
                }
            }
            Text(
                text = "SKY STONE",
                fontSize = 20.sp,
                fontWeight = FontWeight.Medium,
                letterSpacing = 0.2.sp,
                color = palette.ink,
                maxLines = 1
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = if (state.lampOn) {
                    "${state.lampPattern.labelKo} · 밝기 ${state.lampBrightness}%"
                } else {
                    "무드등 꺼짐"
                },
                fontSize = 12.5.sp,
                fontStyle = FontStyle.Italic,
                color = palette.muted,
                maxLines = 1
            )
        }

        // ── Tactile brass-knob sliders ──
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 2.dp),
            verticalArrangement = Arrangement.spacedBy(22.dp)
        ) {
            TactileKnobSlider(
                value = state.lampBrightness,
                range = 0..100,
                label = "밝기",
                valueText = "${state.lampBrightness}%",
                icon = Icons.Rounded.WbSunny,
                onValueChange = { value -> onBrightnessChange(value, false) },
                onValueChangeFinished = { value -> onBrightnessChange(value, true) },
                contentDescription = "무드등 밝기"
            )
            TactileKnobSlider(
                value = state.volume,
                range = 0..30,
                label = "볼륨",
                valueText = "${state.volume} / 30",
                icon = Icons.AutoMirrored.Rounded.VolumeUp,
                onValueChange = { value -> onVolumeChange(value, false) },
                onValueChangeFinished = { value -> onVolumeChange(value, true) },
                contentDescription = "스톤 볼륨"
            )
        }

        // ── Compact ritual cards (both can be ON at the same time) ──
        val sleep = state.sleepTimer
        val sleepActive = sleep.isActive
        val sleepSubtitle = if (sleepActive) {
            val leftMin = ceil(sleep.remainingSeconds / 60.0).toInt().coerceAtLeast(1)
            "${leftMin}분 남음 · 밝기 ${state.lampBrightness}%"
        } else {
            "${state.sleepMinutes}분 · 서서히 소등"
        }
        val rampMinutes = (state.alarmFadeSeconds / 60).coerceAtLeast(1)
        val wakeTimeText = "%02d:%02d".format(state.alarmHour, state.alarmMinute)
        val wakeSubtitle = when {
            state.alarmEnabled && state.isAlarmRinging -> "일출 중 · 밝기 ${state.lampBrightness}%"
            state.alarmEnabled -> "$wakeTimeText 대기 중"
            else -> "$wakeTimeText · ${rampMinutes}분 전"
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            RitualMiniCard(
                icon = Icons.Rounded.NightsStay,
                title = "수면 디밍",
                subtitle = sleepSubtitle,
                active = sleepActive,
                pillChecked = sleepActive,
                onPillChange = onSleepToggle,
                onClick = onOpenTimers,
                modifier = Modifier.weight(1f)
            )
            RitualMiniCard(
                icon = Icons.Rounded.WbSunny,
                title = "일출 기상",
                subtitle = wakeSubtitle,
                active = state.alarmEnabled,
                pillChecked = state.alarmEnabled,
                onPillChange = onWakeToggle,
                onClick = onOpenTimers,
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun ChargeBadge(
    text: String,
    modifier: Modifier = Modifier
) {
    val palette = LocalStonePalette.current
    val shape = RoundedCornerShape(50)
    Box(
        modifier = modifier
            .shadow(
                elevation = 4.dp,
                shape = shape,
                clip = false,
                ambientColor = Color(0x1F26211C),
                spotColor = Color(0x1F26211C)
            )
            .clip(shape)
            .background(Color(0xEBFAF7F0))
            .border(1.dp, palette.sage.copy(alpha = 0.48f), shape)
            .padding(horizontal = 12.dp, vertical = 4.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            fontSize = 11.5.sp,
            fontWeight = FontWeight.SemiBold,
            color = palette.deepSage,
            maxLines = 1,
            softWrap = false
        )
    }
}

@Composable
private fun RitualMiniCard(
    icon: ImageVector,
    title: String,
    subtitle: String,
    active: Boolean,
    pillChecked: Boolean,
    onPillChange: (Boolean) -> Unit,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalStonePalette.current
    val shape = RoundedCornerShape(16.dp)
    Column(
        modifier = modifier
            .clip(shape)
            .background(if (active) Color(0xFFF4F6F1) else palette.card)
            .border(1.dp, if (active) palette.sage else palette.ink.copy(alpha = 0.28f), shape)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 15.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = palette.ink.copy(alpha = 0.78f),
                modifier = Modifier.size(20.dp)
            )
            BrassPillSwitch(
                checked = pillChecked,
                onCheckedChange = onPillChange,
                contentDescription = "${title} 바로 켜기/끄기"
            )
        }
        Text(
            text = title,
            fontSize = 14.sp,
            fontWeight = FontWeight.SemiBold,
            color = palette.ink,
            maxLines = 1
        )
        Text(
            text = subtitle,
            fontSize = 11.5.sp,
            fontWeight = if (active) FontWeight.Medium else FontWeight.Normal,
            color = if (active) Color(0xFF3D4A35) else palette.muted,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
