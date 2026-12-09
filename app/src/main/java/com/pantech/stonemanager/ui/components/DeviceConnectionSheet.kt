package com.pantech.stonemanager.ui.components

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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.BluetoothConnected
import androidx.compose.material.icons.rounded.BluetoothSearching
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Nfc
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.pantech.stonemanager.StoneUiState
import com.pantech.stonemanager.bluetooth.ConnectionStatus
import com.pantech.stonemanager.bluetooth.DiscoveredStoneDevice
import com.pantech.stonemanager.data.AudioOutputMode
import com.pantech.stonemanager.permissions.PermissionSnapshot
import com.pantech.stonemanager.permissions.StonePermissions
import com.pantech.stonemanager.ui.theme.LocalStonePalette

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DeviceConnectionSheet(
    state: StoneUiState,
    permissions: PermissionSnapshot,
    onDismiss: () -> Unit,
    onRequestPermissions: () -> Unit,
    onRefreshDevices: () -> Unit,
    onToggleScan: () -> Unit,
    onConnect: (String) -> Unit,
    onDisconnect: () -> Unit,
    onUpdateAudioOutputMode: (AudioOutputMode) -> Unit,
    onRetryA2dp: () -> Unit
) {
    val palette = LocalStonePalette.current
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = palette.cardGlassElevated,
        contentColor = palette.textPrimary
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp)
                .navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "SKY STONE 연결 및 권한",
                        style = MaterialTheme.typography.titleLarge,
                        color = palette.textPrimary
                    )
                    Text(
                        text = "GAIA SPP · 표준 SPP 자동 선택",
                        style = MaterialTheme.typography.bodyMedium,
                        color = palette.textSecondary
                    )
                }
                if (state.connectionStatus == ConnectionStatus.CONNECTED) {
                    TextButton(onClick = onDisconnect) {
                        Text("연결 해제", color = palette.accentRed)
                    }
                }
            }

            if (!permissions.bluetoothGranted) {
                PermissionWarningBanner(
                    title = "블루투스 권한이 필요합니다",
                    description = "Android 12+ 기기에서 스톤(SL-100)을 검색하고 SPP로 연결하려면 근처 기기 권한이 필요합니다.",
                    actionLabel = "권한 허용",
                    onAction = onRequestPermissions,
                    onSettings = { StonePermissions.openAppSettings(context) }
                )
            } else {
                // Device discovery bar
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Button(
                        onClick = onToggleScan,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (state.isScanning) palette.accentRed else palette.accentBlue,
                            contentColor = Color.White
                        ),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.BluetoothSearching,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(if (state.isScanning) "검색 중지" else "주변 기기 검색")
                    }

                    OutlinedButton(
                        onClick = onRefreshDevices,
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = "페어링 목록 새로고침",
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }

                // Device list
                GlassCard(contentPadding = 12.dp) {
                    if (state.discoveredDevices.isEmpty()) {
                        Text(
                            text = "페어링되거나 검색된 기기가 없습니다.\n시스템 블루투스 설정에서 'SKY STONE' 또는 'SL-100'을 페어링한 뒤 새로고침하세요.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = palette.textSecondary,
                            modifier = Modifier.padding(8.dp)
                        )
                    } else {
                        state.discoveredDevices.forEachIndexed { index, device ->
                            val isConnected = state.connectionStatus == ConnectionStatus.CONNECTED &&
                                state.connectedDevice?.address == device.address
                            val isConnecting = state.connectionStatus == ConnectionStatus.CONNECTING &&
                                (state.connectingAddress.equals(device.address, ignoreCase = true) ||
                                    state.connectedDevice?.address.equals(device.address, ignoreCase = true))
                            DeviceRow(
                                device = device,
                                isConnected = isConnected,
                                isConnecting = isConnecting,
                                onClick = { onConnect(device.address) }
                            )
                            if (index < state.discoveredDevices.lastIndex) {
                                HorizontalDivider(
                                    color = palette.divider,
                                    modifier = Modifier.padding(vertical = 6.dp)
                                )
                            }
                        }
                    }
                }

                if (state.connectionStatus == ConnectionStatus.ERROR && state.errorMessage != null) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(palette.accentRed.copy(alpha = 0.14f))
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.Top,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.ErrorOutline,
                            contentDescription = null,
                            tint = palette.accentRed,
                            modifier = Modifier.size(18.dp)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = state.errorMessage,
                                style = MaterialTheme.typography.bodyMedium,
                                color = palette.textPrimary
                            )
                            Text(
                                text = "시도별 결과는 진단 탭의 패킷 로그에서 확인할 수 있습니다",
                                style = MaterialTheme.typography.labelSmall,
                                color = palette.textSecondary
                            )
                        }
                    }
                }
            }

            // Audio output routing: STONE speaker (A2DP) vs lamp-only
            SectionHeader(
                title = "오디오 출력",
                subtitle = "제어 링크(GAIA)와 별개로, 폰 소리를 어디로 낼지 정합니다"
            )

            GlassCard(contentPadding = 14.dp) {
                AudioModeRow(
                    mode = AudioOutputMode.STONE_A2DP,
                    selected = state.audioOutputMode == AudioOutputMode.STONE_A2DP,
                    title = "스톤 오디오 함께 연결",
                    description = "연결 시 스톤 스피커(A2DP)도 함께 붙여 음악이 스톤으로 나갑니다. Android가 막으면 아래에서 블루투스 설정으로 안내합니다.",
                    onClick = { onUpdateAudioOutputMode(AudioOutputMode.STONE_A2DP) }
                )
                HorizontalDivider(color = palette.divider, modifier = Modifier.padding(vertical = 10.dp))
                AudioModeRow(
                    mode = AudioOutputMode.LAMP_ONLY,
                    selected = state.audioOutputMode == AudioOutputMode.LAMP_ONLY,
                    title = "무드등·충전 전용 (다른 스피커 재생)",
                    description = "A2DP를 강제하지 않습니다. 폰이나 다른 블루투스 스피커로 음악을 재생하면서 스톤은 비주얼라이저 무드등과 충전만 담당합니다.",
                    onClick = { onUpdateAudioOutputMode(AudioOutputMode.LAMP_ONLY) }
                )

                HorizontalDivider(color = palette.divider, modifier = Modifier.padding(vertical = 10.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = when {
                            state.audioOutputMode == AudioOutputMode.LAMP_ONLY -> Icons.Rounded.Settings
                            state.isA2dpConnected -> Icons.Rounded.CheckCircle
                            else -> Icons.Rounded.GraphicEq
                        },
                        contentDescription = null,
                        tint = when {
                            state.audioOutputMode == AudioOutputMode.LAMP_ONLY -> palette.textTertiary
                            state.isA2dpConnected -> palette.accentGreen
                            else -> palette.accentAmber
                        },
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = buildString {
                            when {
                                state.audioOutputMode == AudioOutputMode.LAMP_ONLY ->
                                    append("무드등·충전 전용 모드 — 음악은 다른 기기로 재생합니다")
                                state.isA2dpConnected -> append("A2DP 오디오 연결됨 (스톤 스피커)")
                                state.isA2dpConnecting -> append("A2DP 연결 시도 중…")
                                else -> append("A2DP 오디오 미연결")
                            }
                            state.a2dpMessage?.takeIf { state.audioOutputMode == AudioOutputMode.STONE_A2DP }?.let {
                                append("\n")
                                append(it)
                            }
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = palette.textSecondary,
                        modifier = Modifier.weight(1f)
                    )
                }

                if (state.audioOutputMode == AudioOutputMode.STONE_A2DP && !state.isA2dpConnected) {
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedButton(onClick = onRetryA2dp, shape = RoundedCornerShape(12.dp)) {
                            Icon(
                                imageVector = Icons.Rounded.Refresh,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("다시 시도", color = palette.textPrimary)
                        }
                        Button(
                            onClick = { StonePermissions.openBluetoothSettings(context) },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = palette.accentBlue,
                                contentColor = Color.White
                            ),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Text("블루투스 설정")
                        }
                    }
                }
            }

            // Permissions checklist
            SectionHeader(
                title = "런타임 권한 상태",
                subtitle = "비주얼라이저, 예약 알람, NFC 웰컴 기능을 위해 확인하세요"
            )

            GlassCard(contentPadding = 14.dp) {
                PermissionRow(
                    icon = Icons.Rounded.Bluetooth,
                    title = "근처 블루투스 기기 (CONNECT / SCAN)",
                    granted = permissions.bluetoothGranted,
                    hint = if (permissions.bluetoothGranted) "허용됨" else "거부됨 — 스톤 제어에 필수",
                    onFix = onRequestPermissions,
                    onSettings = { StonePermissions.openAppSettings(context) }
                )
                HorizontalDivider(color = palette.divider, modifier = Modifier.padding(vertical = 8.dp))
                PermissionRow(
                    icon = Icons.Rounded.GraphicEq,
                    title = "오디오 출력 분석 (RECORD_AUDIO)",
                    granted = permissions.recordAudioGranted,
                    hint = if (permissions.recordAudioGranted) "허용됨 — Visualizer(0) 내부 믹스 사용" else "거부됨 — 유튜브 뮤직 비주얼라이저에 필요",
                    onFix = onRequestPermissions,
                    onSettings = { StonePermissions.openAppSettings(context) }
                )
                HorizontalDivider(color = palette.divider, modifier = Modifier.padding(vertical = 8.dp))
                PermissionRow(
                    icon = Icons.Rounded.Notifications,
                    title = "알림 표시 (POST_NOTIFICATIONS)",
                    granted = permissions.notificationsGranted,
                    hint = if (permissions.notificationsGranted) "허용됨" else "거부됨 — 포그라운드 제어 및 알람 안내",
                    onFix = onRequestPermissions,
                    onSettings = { StonePermissions.openAppSettings(context) }
                )
                HorizontalDivider(color = palette.divider, modifier = Modifier.padding(vertical = 8.dp))
                PermissionRow(
                    icon = Icons.Rounded.Alarm,
                    title = "정확한 알람 (SCHEDULE_EXACT_ALARM)",
                    granted = permissions.exactAlarmGranted,
                    hint = if (permissions.exactAlarmGranted) "허용됨" else "설정 필요 — 정확한 시각 무드등 알람",
                    onFix = { StonePermissions.openExactAlarmSettings(context) },
                    onSettings = { StonePermissions.openExactAlarmSettings(context) }
                )
                HorizontalDivider(color = palette.divider, modifier = Modifier.padding(vertical = 8.dp))
                PermissionRow(
                    icon = Icons.Rounded.Nfc,
                    title = "NFC 원터치 태그 (NFC)",
                    granted = permissions.nfcAvailable && permissions.nfcEnabled,
                    hint = when {
                        !permissions.nfcAvailable -> "이 기기는 NFC를 지원하지 않습니다"
                        permissions.nfcEnabled -> "활성화됨 — 스톤 상단에 태그하세요"
                        else -> "NFC 꺼짐 — 설정에서 켜주세요"
                    },
                    onFix = { StonePermissions.openNfcSettings(context) },
                    onSettings = { StonePermissions.openNfcSettings(context) }
                )
            }
        }
    }
}

@Composable
private fun AudioModeRow(
    mode: AudioOutputMode,
    selected: Boolean,
    title: String,
    description: String,
    onClick: () -> Unit
) {
    val palette = LocalStonePalette.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.Top
    ) {
        Icon(
            imageVector = if (selected) Icons.Rounded.CheckCircle else Icons.Rounded.Bluetooth,
            contentDescription = null,
            tint = if (selected) palette.accentGreen else palette.textTertiary,
            modifier = Modifier
                .padding(top = 2.dp)
                .size(18.dp)
        )
        Spacer(modifier = Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                color = palette.textPrimary
            )
            Text(
                text = description,
                style = MaterialTheme.typography.bodySmall,
                color = palette.textSecondary
            )
        }
    }
}

@Composable
private fun DeviceRow(
    device: DiscoveredStoneDevice,
    isConnected: Boolean,
    isConnecting: Boolean,
    onClick: () -> Unit
) {
    val palette = LocalStonePalette.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(CircleShape)
                .background(
                    if (isConnected) palette.accentGreen.copy(alpha = 0.16f)
                    else palette.accentBlue.copy(alpha = 0.14f)
                ),
            contentAlignment = Alignment.Center
        ) {
            if (isConnecting) {
                CircularProgressIndicator(
                    modifier = Modifier.size(18.dp),
                    strokeWidth = 2.dp,
                    color = palette.accentBlue
                )
            } else {
                Icon(
                    imageVector = if (isConnected) Icons.Rounded.BluetoothConnected else Icons.Rounded.Bluetooth,
                    contentDescription = null,
                    tint = if (isConnected) palette.accentGreen else palette.accentBlue,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = device.name,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = palette.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (device.isLikelyStone) {
                    Text(
                        text = "STONE",
                        style = MaterialTheme.typography.labelSmall,
                        color = palette.accentAmber,
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(palette.accentAmber.copy(alpha = 0.16f))
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
            }
            Text(
                text = buildString {
                    append(device.address)
                    if (device.isBonded) append(" · 페어링됨")
                    device.rssi?.let { append(" · ${it} dBm") }
                    if (isConnecting) append(" · 연결 시도 중...")
                },
                style = MaterialTheme.typography.bodyMedium,
                color = if (isConnecting) palette.accentBlue else palette.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Text(
            text = when {
                isConnected -> "연결됨"
                isConnecting -> "연결 중…"
                else -> "연결"
            },
            style = MaterialTheme.typography.labelLarge,
            color = if (isConnected) palette.accentGreen else palette.accentBlue
        )
    }
}

@Composable
private fun PermissionRow(
    icon: ImageVector,
    title: String,
    granted: Boolean,
    hint: String,
    onFix: () -> Unit,
    onSettings: () -> Unit
) {
    val palette = LocalStonePalette.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (granted) palette.accentGreen else palette.accentAmber,
            modifier = Modifier.size(20.dp)
        )
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                color = palette.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = hint,
                style = MaterialTheme.typography.bodyMedium,
                color = palette.textSecondary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
        if (granted) {
            Icon(
                imageVector = Icons.Rounded.CheckCircle,
                contentDescription = "허용됨",
                tint = palette.accentGreen,
                modifier = Modifier.size(20.dp)
            )
        } else {
            Row(verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = onFix) {
                    Text("허용", color = palette.accentBlue)
                }
                IconButton(onClick = onSettings, modifier = Modifier.size(32.dp)) {
                    Icon(
                        imageVector = Icons.Rounded.Settings,
                        contentDescription = "앱 설정 열기",
                        tint = palette.textSecondary,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}

@Composable
fun PermissionWarningBanner(
    title: String,
    description: String,
    actionLabel: String,
    onAction: () -> Unit,
    onSettings: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val palette = LocalStonePalette.current
    val shape = RoundedCornerShape(20.dp)
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(palette.accentAmber.copy(alpha = 0.14f))
            .border(1.dp, palette.accentAmber.copy(alpha = 0.35f), shape)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            color = palette.textPrimary
        )
        Text(
            text = description,
            style = MaterialTheme.typography.bodyMedium,
            color = palette.textSecondary
        )
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Button(
                onClick = onAction,
                colors = ButtonDefaults.buttonColors(
                    containerColor = palette.accentAmber,
                    contentColor = Color.Black
                ),
                shape = RoundedCornerShape(12.dp)
            ) {
                Text(actionLabel, fontWeight = FontWeight.SemiBold)
            }
            if (onSettings != null) {
                OutlinedButton(
                    onClick = onSettings,
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text("시스템 설정", color = palette.textPrimary)
                }
            }
        }
    }
}
