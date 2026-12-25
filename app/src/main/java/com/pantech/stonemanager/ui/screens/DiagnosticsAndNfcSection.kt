package com.pantech.stonemanager.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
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
import com.pantech.stonemanager.permissions.StonePermissions
import com.pantech.stonemanager.protocol.AlertColorType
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

/**
 * 기기 tab (web `pane-device` + the native NFC section):
 * - telemetry tiles: phone battery % + charging type, STONE battery, DC state, RSSI, device name,
 *   firmware
 * - welcome lighting (3 modes) and alert lighting (7 colours)
 * - NFC one-touch controls and tag status
 * - connection log with a one-tap 복사 button
 *
 * The old EQ / bass-boost / 3D / LED diagnostic probes are gone from the UI; the protocol codec in
 * `AlphaSpeakProtocol` / `StoneBluetoothClient` is untouched and simply unused by the screens.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DiagnosticsAndNfcSection(
    state: StoneUiState,
    phoneBattery: PhoneBatteryState,
    onUpdateNfcConfig: (enabled: Boolean, light: WelcomeLightType, soundEnabled: Boolean) -> Unit,
    onTestWelcome: (WelcomeLightType) -> Unit,
    onTestAlert: (AlertColorType) -> Unit,
    onRefreshTelemetry: () -> Unit,
    onOpenConnection: () -> Unit,
    onDisconnect: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalStonePalette.current
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    var copied by remember { mutableStateOf(false) }

    val logText = remember(state.packetLogs) { buildLogText(state.packetLogs) }

    LaunchedEffect(copied) {
        if (copied) {
            delay(1400L)
            copied = false
        }
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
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
                        label = "내 폰 배터리",
                        value = phoneBattery.deviceTabLabel,
                        modifier = Modifier.weight(1f).fillMaxHeight()
                    )
                    InfoTile(
                        label = "스톤 배터리*",
                        value = state.batteryPercentEstimate?.let { "$it%" } ?: "-",
                        modifier = Modifier.weight(1f).fillMaxHeight()
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Min),
                    horizontalArrangement = Arrangement.spacedBy(9.dp)
                ) {
                    InfoTile(
                        label = "스톤 전원/DC",
                        value = state.powerState.labelKo,
                        modifier = Modifier.weight(1f).fillMaxHeight()
                    )
                    InfoTile(
                        label = "신호(RSSI)",
                        value = state.rssiDbm?.let { "$it dBm" } ?: "-",
                        modifier = Modifier.weight(1f).fillMaxHeight()
                    )
                }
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
            }

            Spacer(modifier = Modifier.height(9.dp))
            Text(
                text = "* 스톤은 상시 전원 연결 시 배터리 수치가 고정값일 수 있어요.",
                fontSize = 11.sp,
                lineHeight = 15.sp,
                color = palette.muted
            )

            Spacer(modifier = Modifier.height(12.dp))
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(7.dp),
                verticalArrangement = Arrangement.spacedBy(7.dp)
            ) {
                SoftButton(text = "스톤 연결", onClick = onOpenConnection)
                SoftButton(text = "상태 새로 읽기", onClick = onRefreshTelemetry)
                SoftButton(
                    text = "연결 해제",
                    onClick = onDisconnect,
                    danger = true,
                    enabled = state.connectionStatus == ConnectionStatus.CONNECTED
                )
            }
        }

        // ── 웰컴 라이팅 ──
        GlassCard(modifier = Modifier.fillMaxWidth()) {
            CardLabel(title = "웰컴 라이팅")
            Spacer(modifier = Modifier.height(12.dp))
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(7.dp),
                verticalArrangement = Arrangement.spacedBy(7.dp)
            ) {
                WelcomeLightType.entries.forEach { light ->
                    SoftButton(
                        text = light.labelKo,
                        selected = state.nfcWelcomeLight == light,
                        onClick = {
                            onUpdateNfcConfig(state.nfcWelcomeEnabled, light, state.nfcWelcomeSoundEnabled)
                            onTestWelcome(light)
                        }
                    )
                }
            }
            Spacer(modifier = Modifier.height(12.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "웰컴 사운드",
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = palette.ink
                )
                BrassPillSwitch(
                    checked = state.nfcWelcomeSoundEnabled,
                    onCheckedChange = {
                        onUpdateNfcConfig(state.nfcWelcomeEnabled, state.nfcWelcomeLight, it)
                    },
                    contentDescription = "웰컴 사운드"
                )
            }
        }

        // ── 알람 라이팅 ──
        GlassCard(modifier = Modifier.fillMaxWidth()) {
            CardLabel(title = "알람 라이팅")
            Spacer(modifier = Modifier.height(12.dp))
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(7.dp),
                verticalArrangement = Arrangement.spacedBy(7.dp)
            ) {
                AlertColorType.entries.forEach { color ->
                    SoftButton(
                        text = color.labelKo,
                        onClick = { onTestAlert(color) }
                    )
                }
            }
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

        // ── 연결 로그 ──
        GlassCard(modifier = Modifier.fillMaxWidth()) {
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
