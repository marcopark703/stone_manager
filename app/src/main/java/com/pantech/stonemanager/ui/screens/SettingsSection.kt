package com.pantech.stonemanager.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pantech.stonemanager.BuildConfig
import com.pantech.stonemanager.StoneUiState
import com.pantech.stonemanager.bluetooth.ConnectionStatus
import com.pantech.stonemanager.bluetooth.PacketLogEntry
import com.pantech.stonemanager.permissions.PermissionSnapshot
import com.pantech.stonemanager.permissions.StonePermissions
import com.pantech.stonemanager.protocol.WelcomeLightType
import com.pantech.stonemanager.ui.components.BrassPillSwitch
import com.pantech.stonemanager.ui.components.CardLabel
import com.pantech.stonemanager.ui.components.GlassCard
import com.pantech.stonemanager.ui.components.PhoneBatteryState
import com.pantech.stonemanager.ui.components.SoftButton
import com.pantech.stonemanager.ui.theme.LocalStonePalette
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private data class MissingPermission(
    val icon: ImageVector,
    val title: String,
    val hint: String,
    val fixLabel: String,
    val onFix: () -> Unit,
    val onSettings: () -> Unit
)

/**
 * 설정 tab (v2.1.1):
 * - 연결 card: one clean 다시 연결 / 연결 해제 row; a compact paired-STONE selector only when 2+
 *   STONE devices are paired; a single 블루투스 설정 열기 button only when none is paired.
 * - telemetry card: device name, firmware, RSSI, DC state, STONE battery, phone battery.
 * - NFC one-touch card.
 * - permissions card: rendered ONLY while a required permission is still missing.
 * - developer diagnostic logs: collapsed behind a subtle row at the very bottom.
 *
 * The old dead 오디오 출력 (A2DP) toggle and the Bluetooth device-list sheet are gone from the UI;
 * the protocol/client code underneath is untouched.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsSection(
    state: StoneUiState,
    phoneBattery: PhoneBatteryState,
    permissions: PermissionSnapshot,
    onRequestPermissions: () -> Unit,
    onRefreshTelemetry: () -> Unit,
    onReconnect: () -> Unit,
    onConnect: (String) -> Unit,
    onDisconnect: () -> Unit,
    onUpdateNfcConfig: (enabled: Boolean, light: WelcomeLightType, soundEnabled: Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalStonePalette.current
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    var copied by remember { mutableStateOf(false) }
    var logsExpanded by rememberSaveable { mutableStateOf(false) }

    val logText = remember(state.packetLogs) { buildLogText(state.packetLogs) }

    LaunchedEffect(copied) {
        if (copied) {
            delay(1400L)
            copied = false
        }
    }

    val pairedStoneDevices = remember(state.discoveredDevices) {
        state.discoveredDevices.filter { it.isBonded && it.isLikelyStone }
    }

    val missingPermissions = buildList {
        if (!permissions.bluetoothGranted) {
            add(
                MissingPermission(
                    icon = Icons.Rounded.Bluetooth,
                    title = "근처 블루투스 기기",
                    hint = "거부됨 — 스톤 제어에 필수",
                    fixLabel = "허용",
                    onFix = onRequestPermissions,
                    onSettings = { StonePermissions.openAppSettings(context) }
                )
            )
        }
        if (!permissions.notificationsGranted) {
            add(
                MissingPermission(
                    icon = Icons.Rounded.Notifications,
                    title = "알림 표시",
                    hint = "거부됨 — 포그라운드 제어 및 알람 안내",
                    fixLabel = "허용",
                    onFix = onRequestPermissions,
                    onSettings = { StonePermissions.openAppSettings(context) }
                )
            )
        }
        if (!permissions.exactAlarmGranted) {
            add(
                MissingPermission(
                    icon = Icons.Rounded.Alarm,
                    title = "정확한 알람",
                    hint = "설정 필요 — 정확한 시각 무드등 알람",
                    fixLabel = "설정",
                    onFix = { StonePermissions.openExactAlarmSettings(context) },
                    onSettings = { StonePermissions.openExactAlarmSettings(context) }
                )
            )
        }
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // ── 연결 ──
        GlassCard(modifier = Modifier.fillMaxWidth()) {
            val connected = state.connectionStatus == ConnectionStatus.CONNECTED
            val connecting = state.connectionStatus == ConnectionStatus.CONNECTING
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "스톤 연결",
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = palette.ink,
                        maxLines = 1
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = when (state.connectionStatus) {
                            ConnectionStatus.CONNECTED -> "연결됨"
                            ConnectionStatus.CONNECTING -> "연결 중…"
                            ConnectionStatus.ERROR -> "연결 오류"
                            ConnectionStatus.DISCONNECTED -> "연결 안 됨"
                        },
                        fontSize = 11.5.sp,
                        color = palette.muted,
                        maxLines = 1
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                when {
                    connected -> SoftButton(
                        text = "연결 해제",
                        onClick = onDisconnect,
                        danger = true
                    )
                    connecting -> SoftButton(
                        text = "연결 중…",
                        onClick = {},
                        enabled = false
                    )
                    else -> SoftButton(
                        text = "다시 연결",
                        icon = Icons.Rounded.Refresh,
                        onClick = onReconnect,
                        selected = true
                    )
                }
            }

            if (pairedStoneDevices.size >= 2) {
                // 2대 이상 페어링된 경우에만: 기기를 골라 바로 전환하는 컴팩트 선택 줄.
                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    text = "페어링된 스톤",
                    fontSize = 11.5.sp,
                    color = palette.muted
                )
                Spacer(modifier = Modifier.height(6.dp))
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(7.dp),
                    verticalArrangement = Arrangement.spacedBy(7.dp)
                ) {
                    pairedStoneDevices.forEach { device ->
                        val isCurrent = state.connectedDevice?.address == device.address
                        SoftButton(
                            text = device.name,
                            selected = isCurrent,
                            onClick = { if (!isCurrent) onConnect(device.address) }
                        )
                    }
                }
            } else if (pairedStoneDevices.isEmpty() && permissions.bluetoothGranted) {
                // 페어링된 스톤이 한 대도 없을 때만: 시스템 블루투스 설정으로 보내는 버튼 하나.
                Spacer(modifier = Modifier.height(10.dp))
                SoftButton(
                    text = "블루투스 설정 열기",
                    onClick = { StonePermissions.openBluetoothSettings(context) }
                )
            }
        }

        // ── 배터리 · 상태 ──
        GlassCard(modifier = Modifier.fillMaxWidth()) {
            CardLabel(title = "배터리 · 상태", trailing = "v${BuildConfig.VERSION_NAME}")
            Spacer(modifier = Modifier.height(12.dp))

            Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Min),
                    horizontalArrangement = Arrangement.spacedBy(9.dp)
                ) {
                    InfoTile(
                        label = "기기 이름",
                        value = state.deviceName.ifBlank { "-" },
                        modifier = Modifier.weight(1f).fillMaxHeight()
                    )
                    InfoTile(
                        label = "펌웨어",
                        value = state.firmwareVersion.ifBlank { "-" },
                        modifier = Modifier.weight(1f).fillMaxHeight()
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Min),
                    horizontalArrangement = Arrangement.spacedBy(9.dp)
                ) {
                    InfoTile(
                        label = "신호(RSSI)",
                        value = state.rssiDbm?.let { "$it dBm" } ?: "-",
                        modifier = Modifier.weight(1f).fillMaxHeight()
                    )
                    InfoTile(
                        label = "스톤 전원/DC",
                        value = state.powerState.labelKo,
                        modifier = Modifier.weight(1f).fillMaxHeight()
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Min),
                    horizontalArrangement = Arrangement.spacedBy(9.dp)
                ) {
                    InfoTile(
                        label = "스톤 배터리*",
                        value = state.batteryPercentEstimate?.let { "$it%" } ?: "-",
                        modifier = Modifier.weight(1f).fillMaxHeight()
                    )
                    InfoTile(
                        label = "내 폰 배터리",
                        value = phoneBattery.deviceTabLabel,
                        modifier = Modifier.weight(1f).fillMaxHeight()
                    )
                }
            }

            Spacer(modifier = Modifier.height(9.dp))
            Text(
                text = "* 스톤은 상시 전원 연결 시 배터리 수치가 고정값일 수 있어요.",
                fontSize = 11.sp,
                lineHeight = 15.sp,
                color = palette.muted
            )

            Spacer(modifier = Modifier.height(12.dp))
            SoftButton(
                text = "상태 새로 읽기",
                icon = Icons.Rounded.Refresh,
                onClick = onRefreshTelemetry
            )
        }

        // ── NFC 원터치 ──
        GlassCard(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "NFC 원터치",
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = palette.ink,
                        maxLines = 1
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = when {
                            !state.nfcAvailable -> "이 기기는 NFC를 지원하지 않습니다"
                            state.nfcEnabled -> "스톤에 태그하면 켜고 웰컴 효과가 나옵니다"
                            else -> "시스템 NFC가 꺼져 있습니다"
                        },
                        fontSize = 11.5.sp,
                        lineHeight = 16.sp,
                        color = palette.muted,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                BrassPillSwitch(
                    checked = state.nfcWelcomeEnabled,
                    onCheckedChange = {
                        onUpdateNfcConfig(it, state.nfcWelcomeLight, state.nfcWelcomeSoundEnabled)
                    },
                    contentDescription = "NFC 원터치"
                )
            }

            if (state.nfcAvailable && !state.nfcEnabled) {
                Spacer(modifier = Modifier.height(10.dp))
                SoftButton(
                    text = "NFC 설정 열기",
                    onClick = { StonePermissions.openNfcSettings(context) }
                )
            }

            if (state.lastNfcEventMessage != null) {
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "최근 태그: ${state.lastNfcEventMessage}",
                    fontSize = 12.sp,
                    lineHeight = 17.sp,
                    color = palette.muted,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        // ── 권한: 필수 권한이 하나라도 빠져 있을 때만 표시한다 ──
        if (missingPermissions.isNotEmpty()) {
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                CardLabel(title = "권한")
                Spacer(modifier = Modifier.height(10.dp))
                missingPermissions.forEachIndexed { index, item ->
                    if (index > 0) {
                        HorizontalDivider(
                            color = palette.border,
                            modifier = Modifier.padding(vertical = 8.dp)
                        )
                    }
                    MissingPermissionRow(item = item)
                }
            }
        }

        // ── 개발자 진단 로그: 기본 접힘 ──
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .clickable { logsExpanded = !logsExpanded }
                    .padding(horizontal = 6.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "개발자 진단 로그",
                    fontSize = 12.sp,
                    color = palette.muted
                )
                Icon(
                    imageVector = if (logsExpanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                    contentDescription = if (logsExpanded) "로그 접기" else "로그 펼치기",
                    tint = palette.muted,
                    modifier = Modifier.size(18.dp)
                )
            }
            if (logsExpanded) {
                Spacer(modifier = Modifier.height(8.dp))
                GlassCard(modifier = Modifier.fillMaxWidth(), contentPadding = 14.dp) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CardLabel(
                            title = "연결 로그",
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        SoftButton(
                            text = if (copied) "복사됨" else "복사",
                            selected = copied,
                            onClick = {
                                clipboard.setText(AnnotatedString(logText.ifBlank { "대기 중..." }))
                                copied = true
                            }
                        )
                    }
                    Spacer(modifier = Modifier.height(12.dp))
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 190.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color(0xFF1C1916))
                    ) {
                        val scrollState = rememberScrollState()
                        Text(
                            text = logText.ifBlank { "대기 중..." },
                            modifier = Modifier
                                .fillMaxWidth()
                                .verticalScroll(scrollState)
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            fontFamily = FontFamily.Monospace,
                            fontSize = 11.sp,
                            lineHeight = 16.sp,
                            color = Color(0xFFE5DED0)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MissingPermissionRow(item: MissingPermission) {
    val palette = LocalStonePalette.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = item.icon,
            contentDescription = null,
            tint = palette.warn,
            modifier = Modifier.size(20.dp)
        )
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = item.title,
                fontSize = 13.5.sp,
                fontWeight = FontWeight.SemiBold,
                color = palette.ink,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = item.hint,
                fontSize = 11.5.sp,
                lineHeight = 16.sp,
                color = palette.muted,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
        TextButton(onClick = item.onFix) {
            Text(text = item.fixLabel, color = palette.deepSage)
        }
        IconButton(onClick = item.onSettings, modifier = Modifier.size(32.dp)) {
            Icon(
                imageVector = Icons.Rounded.Settings,
                contentDescription = "설정 열기",
                tint = palette.muted,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

@Composable
private fun InfoTile(
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    val palette = LocalStonePalette.current
    val shape = RoundedCornerShape(14.dp)
    Column(
        modifier = modifier
            .clip(shape)
            .background(palette.paper)
            .border(1.dp, palette.border, shape)
            .padding(horizontal = 13.dp, vertical = 11.dp)
    ) {
        Text(
            text = label,
            fontSize = 11.sp,
            color = palette.muted,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(modifier = Modifier.height(3.dp))
        Text(
            text = value,
            fontSize = 14.sp,
            lineHeight = 18.sp,
            fontWeight = FontWeight.Bold,
            color = palette.ink,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
    }
}

private fun buildLogText(entries: List<PacketLogEntry>): String {
    if (entries.isEmpty()) return ""
    val fmt = SimpleDateFormat("HH:mm:ss", Locale.KOREAN)
    return entries.joinToString("\n") { entry ->
        "[${fmt.format(Date(entry.timestampMs))}] ${entry.direction} ${entry.summary}"
    }
}
