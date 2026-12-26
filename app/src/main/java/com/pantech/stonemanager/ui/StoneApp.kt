package com.pantech.stonemanager.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.NightsStay
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.windowsizeclass.WindowSizeClass
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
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
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily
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
import com.pantech.stonemanager.ui.components.MediaTransportRow
import com.pantech.stonemanager.ui.components.PhoneBatteryState
import com.pantech.stonemanager.ui.components.TactileKnobSlider
import com.pantech.stonemanager.ui.components.rememberPhoneBatteryState
import com.pantech.stonemanager.ui.screens.MoodLampSection
import com.pantech.stonemanager.ui.screens.ScheduleSection
import com.pantech.stonemanager.ui.screens.SettingsSection
import com.pantech.stonemanager.ui.theme.LocalStonePalette
import com.pantech.stonemanager.ui.theme.StoneTheme
import kotlinx.coroutines.launch
import kotlin.math.ceil

private enum class StoneTab(
    val label: String,
    val icon: ImageVector
) {
    HOME("홈", Icons.Rounded.Home),
    AMBIENT("조명", Icons.Rounded.Lightbulb),
    TIMER("타이머", Icons.Rounded.Timer),
    SETTINGS("설정", Icons.Rounded.Settings)
}

private val ShellMaxWidth = 520.dp

/**
 * STONE Manager v2.2.1 — the hanji-paper 4-tab UI (홈 · 조명 · 타이머 · 설정): a one-row top header
 * (serif SKY STONE left, ● status + a ↻ reconnect icon only while offline on the right), the real
 * STONE photo tap to toggle the mood light, a slim mini media transport bar beneath it, brass-knob
 * sliders, a live HSV wheel with 6 editable saved colour slots + the hardware lighting effects on
 * 조명, and a quiet 설정 tab with an indie-app footer (업데이트 확인 · 만든 곳 · 오류 신고 · FAQ ·
 * 개발자 응원하기).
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
                        onReconnect = { manager.autoConnectLastOrPaired() },
                        onDismissError = { manager.clearError() }
                    )

                    HorizontalPager(
                        state = pagerState,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                        key = { page -> StoneTab.entries[page].name }
                    ) { page ->
                        when (StoneTab.entries[page]) {
                            StoneTab.HOME -> HomeTab(
                                state = state,
                                phoneBattery = phoneBattery,
                                onToggleLamp = { manager.setLampPower(!manager.state.value.lampOn) },
                                onMediaPrevious = { manager.mediaPrevious() },
                                onMediaPlayPause = { manager.mediaTogglePlayPause() },
                                onMediaNext = { manager.mediaNext() },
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
                                    },
                                    onSaveColorSlot = { index -> manager.saveCurrentColorToSlot(index) },
                                    onClearColorSlot = { index -> manager.clearColorSlot(index) },
                                    onUpdateNfcConfig = { enabled, light, sound ->
                                        manager.updateNfcConfig(enabled, light, sound)
                                    },
                                    onUpdateWelcomeHome = { enabled ->
                                        manager.setWelcomeHomeEnabled(enabled)
                                    },
                                    onTestWelcome = { manager.testWelcomeEffect(it) },
                                    onTestAlert = { manager.testAlertEffect(it) }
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

                            StoneTab.SETTINGS -> TabPageColumn {
                                SettingsSection(
                                    state = state,
                                    phoneBattery = phoneBattery,
                                    permissions = permissions,
                                    onRequestPermissions = onRequestPermissions,
                                    onRefreshTelemetry = { manager.refreshStatus() },
                                    onReconnect = { manager.autoConnectLastOrPaired() },
                                    onConnect = { address -> manager.connect(address) },
                                    onDisconnect = onUserDisconnect,
                                    onUpdateNfcConfig = { enabled, light, sound ->
                                        manager.updateNfcConfig(enabled, light, sound)
                                    }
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
        }
    }
}

/** Scrollable page body shared by the 조명 / 타이머 / 설정 tabs. */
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
    onReconnect: () -> Unit,
    onDismissError: () -> Unit
) {
    val palette = LocalStonePalette.current
    val statusDotColor = when (state.connectionStatus) {
        ConnectionStatus.CONNECTED -> palette.ok
        ConnectionStatus.CONNECTING -> palette.brass
        ConnectionStatus.ERROR -> palette.bad
        ConnectionStatus.DISCONNECTED -> palette.muted.copy(alpha = 0.55f)
    }
    val statusLabel = when (state.connectionStatus) {
        ConnectionStatus.CONNECTED -> "연결됨"
        ConnectionStatus.CONNECTING -> "연결 중…"
        ConnectionStatus.ERROR -> "연결 오류"
        ConnectionStatus.DISCONNECTED -> "연결 안 됨"
    }
    val statusLabelColor = when (state.connectionStatus) {
        ConnectionStatus.CONNECTED -> palette.ok
        ConnectionStatus.CONNECTING -> palette.brass
        ConnectionStatus.ERROR -> palette.bad
        ConnectionStatus.DISCONNECTED -> palette.muted
    }
    // The ↻ reconnect button exists only while there is no link and no attempt in flight.
    val showReconnect = state.connectionStatus != ConnectionStatus.CONNECTED &&
        state.connectionStatus != ConnectionStatus.CONNECTING

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 18.dp, end = 18.dp, top = 6.dp, bottom = 10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // v2.2.0 — one clean row: SKY STONE on the left, ● status (+ ↻ while offline) on the right.
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "SKY STONE",
                fontFamily = FontFamily.Serif,
                fontSize = 20.sp,
                fontWeight = FontWeight.Medium,
                letterSpacing = 2.2.sp,
                color = palette.ink,
                maxLines = 1,
                softWrap = false
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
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
                        fontSize = 12.sp,
                        fontWeight = if (state.connectionStatus == ConnectionStatus.CONNECTED) {
                            FontWeight.SemiBold
                        } else {
                            FontWeight.Medium
                        },
                        color = statusLabelColor,
                        maxLines = 1,
                        softWrap = false
                    )
                }
                if (showReconnect) {
                    ReconnectButton(onClick = onReconnect)
                }
            }
        }

        if (state.errorMessage != null) {
            ErrorNotice(message = state.errorMessage, onDismiss = onDismissError)
        }
    }
}

@Composable
private fun ReconnectButton(onClick: () -> Unit) {
    val palette = LocalStonePalette.current
    Box(
        modifier = Modifier
            .size(30.dp)
            .clip(CircleShape)
            .background(palette.card)
            .border(1.2.dp, palette.ink.copy(alpha = 0.24f), CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = Icons.Rounded.Refresh,
            contentDescription = "다시 연결",
            tint = palette.ink,
            modifier = Modifier.size(15.dp)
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
                // Active tab: solid Ink + bold label with a Sage accent bar. Inactive tabs sit far
                // back (40% ink) so the selected one reads at a glance.
                val contentColor = if (selected) palette.ink else palette.ink.copy(alpha = 0.40f)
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
                            tint = contentColor,
                            modifier = Modifier.size(22.dp)
                        )
                        Text(
                            text = tab.label,
                            fontSize = 11.sp,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                            color = contentColor,
                            maxLines = 1
                        )
                    }
                    if (selected) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopCenter)
                                .padding(top = 7.dp)
                                .size(width = 20.dp, height = 3.dp)
                                .clip(RoundedCornerShape(50))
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
    onToggleLamp: () -> Unit,
    onMediaPrevious: () -> Unit,
    onMediaPlayPause: () -> Unit,
    onMediaNext: () -> Unit,
    onBrightnessChange: (Int, Boolean) -> Unit,
    onVolumeChange: (Int, Boolean) -> Unit,
    onSleepToggle: (Boolean) -> Unit,
    onWakeToggle: (Boolean) -> Unit,
    onOpenTimers: () -> Unit,
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current
    val photoInteraction = remember { MutableInteractionSource() }
    // Smooth photo fade / saturation and lamp glow when the lamp is toggled from the photo itself.
    val lit by animateFloatAsState(
        targetValue = if (state.lampOn) 1f else 0f,
        animationSpec = tween(durationMillis = 450),
        label = "stone_photo_lit"
    )

    // v2.2.1 — v2.2.0 stacked the photo, the sliders and the timer cards at the top of one scroll
    // column: on tall phones the content hugged the top with an empty tail underneath, and the
    // volume slider sat right on top of the timer cards. The three groups (photo + mini player /
    // brass sliders / 수면 디밍 · 일출 기상 cards) now share a viewport-height column with
    // Arrangement.SpaceBetween, so spare height is spread evenly between them. The small bottom
    // paddings inside the first two groups keep a minimum gap when height is tight, and the scroll
    // modifier still takes over on short screens (a weighted Spacer cannot live inside a scroll
    // column, hence the SpaceBetween approach).
    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val viewportHeight = maxHeight

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 14.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            // ── 1. Main: real STONE photo + wireless charging capsule + compact mini player ──
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 10.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                BoxWithConstraints(
                    modifier = Modifier.fillMaxWidth(),
                    contentAlignment = Alignment.Center
                ) {
                    // On short viewports the stage shrinks a little before the page starts scrolling.
                    val stageWidth = minOf(
                        240.dp,
                        maxWidth * 0.68f,
                        maxOf(170.dp, viewportHeight * 0.36f)
                    )
                    val imageHeight = stageWidth * (441f / 640f)
                    val stageHeight = imageHeight + 34.dp + 22.dp
                    Box(modifier = Modifier.size(stageWidth, stageHeight)) {
                        val lampColor = Color(state.lampRed, state.lampGreen, state.lampBlue)
                        // Lamp glow under the stone (fades in/out with `lit`)
                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .padding(bottom = 6.dp)
                                .size(width = stageWidth * 0.79f, height = 110.dp)
                                .background(
                                    brush = Brush.radialGradient(
                                        colors = listOf(
                                            lampColor.copy(alpha = 0.04f + 0.46f * lit),
                                            lampColor.copy(alpha = 0.01f + 0.12f * lit),
                                            Color.Transparent
                                        )
                                    ),
                                    shape = CircleShape
                                )
                        )
                        // Real SL-100 photo — tap toggles the mood light ON/OFF (v2.2.0)
                        Image(
                            painter = painterResource(R.drawable.stone_speaker),
                            contentDescription = if (state.lampOn) {
                                "스톤 무드등 켜짐 · 눌러서 끄기"
                            } else {
                                "스톤 무드등 꺼짐 · 눌러서 켜기"
                            },
                            contentScale = ContentScale.Fit,
                            colorFilter = ColorFilter.colorMatrix(
                                ColorMatrix().apply { setToSaturation(0.55f + 0.45f * lit) }
                            ),
                            modifier = Modifier
                                .align(Alignment.Center)
                                .fillMaxWidth()
                                .padding(top = 34.dp, bottom = 22.dp)
                                .clickable(
                                    interactionSource = photoInteraction,
                                    indication = null,
                                    onClickLabel = if (state.lampOn) "무드등 끄기" else "무드등 켜기",
                                    role = Role.Button,
                                    onClick = {
                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                        onToggleLamp()
                                    }
                                )
                                .alpha(0.62f + 0.38f * lit)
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
                Spacer(modifier = Modifier.height(2.dp))
                // v2.2.0 — sleek mini media transport bar in the spot of the old caption
                MediaTransportRow(
                    isPlaying = state.isMusicPlaying,
                    onPrevious = onMediaPrevious,
                    onPlayPause = onMediaPlayPause,
                    onNext = onMediaNext,
                    compact = true
                )
            }

            // ── 2. Middle: tactile brass-knob sliders ──
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 2.dp)
                    .padding(bottom = 16.dp),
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

            // ── 3. Bottom: compact ritual cards (both can be ON at the same time) ──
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
