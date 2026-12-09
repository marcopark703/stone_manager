package com.pantech.stonemanager.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.Nfc
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.pantech.stonemanager.DiagnosticProbeResult
import com.pantech.stonemanager.StoneUiState
import com.pantech.stonemanager.data.ThemePreference
import com.pantech.stonemanager.permissions.StonePermissions
import com.pantech.stonemanager.protocol.StonePowerState
import com.pantech.stonemanager.protocol.WelcomeLightType
import com.pantech.stonemanager.ui.components.GlassCard
import com.pantech.stonemanager.ui.components.SectionHeader
import com.pantech.stonemanager.ui.theme.LocalStonePalette

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DiagnosticsAndNfcSection(
    state: StoneUiState,
    onUpdateNfcConfig: (enabled: Boolean, light: WelcomeLightType, soundEnabled: Boolean) -> Unit,
    onTestWelcome: (WelcomeLightType) -> Unit,
    onRefreshTelemetry: () -> Unit,
    onProbeAllHiddenGaia: () -> Unit,
    onSetCsrEqPreset: (Int) -> Unit,
    onToggleCsrBassBoost: (Boolean) -> Unit,
    onToggleCsr3d: (Boolean) -> Unit,
    onToggleCsrLed: (Boolean) -> Unit,
    onSelectTheme: (ThemePreference) -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalStonePalette.current
    val context = LocalContext.current
    var showRawLogs by remember { mutableStateOf(false) }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // NFC One-Touch & Welcome Light Card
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
                            .background(palette.accentBlue.copy(alpha = 0.16f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Nfc,
                            contentDescription = null,
                            tint = palette.accentBlue
                        )
                    }
                    Column {
                        Text(
                            text = "NFC 원터치 연결 & 웰컴 효과",
                            style = MaterialTheme.typography.titleMedium,
                            color = palette.textPrimary
                        )
                        Text(
                            text = when {
                                !state.nfcAvailable -> "NFC 하드웨어 없음"
                                state.nfcEnabled -> "표준 Android NfcAdapter 대기 중"
                                else -> "시스템 NFC가 꺼져 있음"
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = palette.textSecondary
                        )
                    }
                }
                Switch(
                    checked = state.nfcWelcomeEnabled,
                    onCheckedChange = {
                        onUpdateNfcConfig(it, state.nfcWelcomeLight, state.nfcWelcomeSoundEnabled)
                    },
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = Color.White,
                        checkedTrackColor = palette.accentBlue
                    )
                )
            }

            if (state.nfcAvailable && !state.nfcEnabled) {
                Spacer(modifier = Modifier.height(10.dp))
                OutlinedButton(
                    onClick = { StonePermissions.openNfcSettings(context) },
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text("NFC 설정 켜기", color = palette.accentAmber)
                }
            }

            if (state.lastNfcEventMessage != null) {
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = "최근 NFC: ${state.lastNfcEventMessage}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = palette.accentGreen
                )
            }

            Spacer(modifier = Modifier.height(14.dp))

            Text(
                text = "웰컴 라이트 패턴 (0x0242)",
                style = MaterialTheme.typography.labelLarge,
                color = palette.textSecondary
            )
            Spacer(modifier = Modifier.height(8.dp))

            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                WelcomeLightType.entries.forEach { light ->
                    val selected = state.nfcWelcomeLight == light
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .background(
                                if (selected) palette.accentBlue.copy(alpha = 0.22f)
                                else palette.sliderTrack
                            )
                            .border(
                                1.dp,
                                if (selected) palette.accentBlue.copy(alpha = 0.7f) else palette.hairlineBorder,
                                RoundedCornerShape(12.dp)
                            )
                            .clickable {
                                onUpdateNfcConfig(
                                    state.nfcWelcomeEnabled,
                                    light,
                                    state.nfcWelcomeSoundEnabled
                                )
                            }
                            .padding(horizontal = 14.dp, vertical = 9.dp)
                    ) {
                        Column {
                            Text(
                                text = light.labelKo,
                                style = MaterialTheme.typography.labelLarge,
                                color = if (selected) palette.textPrimary else palette.textSecondary
                            )
                            Text(
                                text = light.name,
                                style = MaterialTheme.typography.labelSmall,
                                color = palette.textTertiary
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "웰컴 차임 사운드 재생",
                    style = MaterialTheme.typography.bodyLarge,
                    color = palette.textPrimary
                )
                Switch(
                    checked = state.nfcWelcomeSoundEnabled,
                    onCheckedChange = {
                        onUpdateNfcConfig(state.nfcWelcomeEnabled, state.nfcWelcomeLight, it)
                    },
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = Color.White,
                        checkedTrackColor = palette.accentBlue
                    )
                )
            }

            Spacer(modifier = Modifier.height(10.dp))
            OutlinedButton(
                onClick = { onTestWelcome(state.nfcWelcomeLight) },
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("선택한 웰컴 라이트 · 사운드 미리 테스트")
            }
        }

        // Stone Hardware Telemetry Card
        GlassCard {
            SectionHeader(
                title = "스톤 하드웨어 상태 (AlphaSpeak)",
                subtitle = "배터리 · DCSTATE 무선충전 · 휠 버튼 카운터 · MAC",
                trailing = {
                    OutlinedButton(
                        onClick = onRefreshTelemetry,
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("갱신")
                    }
                }
            )
            Spacer(modifier = Modifier.height(12.dp))

            TelemetryLine("전원 / 충전 (DCSTATE)", state.powerState.labelKo)
            TelemetryLine(
                "배터리 단계",
                if (state.batteryStep in 0..5) "${state.batteryStep} / 5 (약 ${state.batteryPercentEstimate ?: 0}%)" else "-"
            )
            TelemetryLine("오디오 출력 (A2DP)", if (state.isA2dpConnected) "연결됨" else "미연결")
            TelemetryLine("펌웨어 버전", state.firmwareVersion)
            TelemetryLine("하드웨어 MAC", state.hardwareMac)
            TelemetryLine("RSSI 신호 강도", state.rssiDbm?.let { "$it dBm" } ?: "-")
            TelemetryLine("상단 휠/버튼 입력 카운트", "${state.wheelCount} (0x0457)")
            TelemetryLine("GAIA 전송 채널", state.activeTransport.label)
        }

        // Hidden CSR GAIA Diagnostic Menu
        GlassCard {
            val diag = state.diagnostics
            SectionHeader(
                title = "숨은 CSR GAIA 음향 · LED 진단",
                subtitle = "GaiaLink 표준 CSR 명령어(EQ / BassBoost / 3D / LED)의 스톤 펌웨어 응답 확인",
                trailing = {
                    Icon(
                        imageVector = Icons.Rounded.BugReport,
                        contentDescription = null,
                        tint = palette.accentAmber
                    )
                }
            )
            Spacer(modifier = Modifier.height(12.dp))

            Button(
                onClick = onProbeAllHiddenGaia,
                colors = ButtonDefaults.buttonColors(
                    containerColor = palette.accentAmber,
                    contentColor = Color.Black
                ),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("숨은 GAIA 기능 전체 프로브 실행", fontWeight = FontWeight.SemiBold)
            }

            Spacer(modifier = Modifier.height(12.dp))

            TelemetryLine("GAIA API 버전 (0x0300)", diag.apiVersion)
            TelemetryLine("펌웨어 빌드 (0x0304)", diag.appVersion)
            TelemetryLine("CSR 배터리 mV (0x0302)", diag.csrBatteryMv?.let { "$it mV" } ?: "-")
            TelemetryLine("최근 이벤트 알림", diag.lastNotification)

            Spacer(modifier = Modifier.height(8.dp))
            HorizontalDivider(color = palette.divider)
            Spacer(modifier = Modifier.height(10.dp))

            ProbeStatusRow(
                name = "EQ 프리셋 (0x0214 / 0x0294)",
                result = diag.eqProbe,
                actionLabel = "Preset ${(diag.eqPreset + 1) % 6}",
                onTest = { onSetCsrEqPreset((diag.eqPreset + 1) % 6) }
            )
            Spacer(modifier = Modifier.height(8.dp))
            ProbeStatusRow(
                name = "베이스 부스트 (0x0215 / 0x0295)",
                result = diag.bassBoostProbe,
                actionLabel = if (diag.bassBoostOn) "끄기" else "켜기",
                onTest = { onToggleCsrBassBoost(!diag.bassBoostOn) }
            )
            Spacer(modifier = Modifier.height(8.dp))
            ProbeStatusRow(
                name = "3D 음향 확장 (0x0216 / 0x0296)",
                result = diag.threeDProbe,
                actionLabel = if (diag.threeDOn) "끄기" else "켜기",
                onTest = { onToggleCsr3d(!diag.threeDOn) }
            )
            Spacer(modifier = Modifier.height(8.dp))
            ProbeStatusRow(
                name = "CSR LED 제어 (0x0207 / 0x0287)",
                result = diag.ledProbe,
                actionLabel = if (diag.csrLedOn) "끄기" else "켜기",
                onTest = { onToggleCsrLed(!diag.csrLedOn) }
            )

            Spacer(modifier = Modifier.height(12.dp))
            OutlinedButton(
                onClick = { showRawLogs = !showRawLogs },
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(if (showRawLogs) "패킷 Hex 로그 숨기기 (${state.packetLogs.size})" else "패킷 Hex 로그 보기 (${state.packetLogs.size})")
            }

            if (showRawLogs && state.packetLogs.isNotEmpty()) {
                Spacer(modifier = Modifier.height(10.dp))
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(Color.Black.copy(alpha = 0.35f))
                        .padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    state.packetLogs.take(18).forEach { entry ->
                        Text(
                            text = "${entry.direction} [${entry.summary}]",
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                            color = when (entry.direction) {
                                "TX" -> palette.accentBlue
                                "SYS" -> palette.accentAmber
                                "ERR" -> palette.accentRed
                                else -> palette.accentGreen
                            },
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }

        // Appearance Theme Card
        GlassCard {
            SectionHeader(
                title = "앱 화면 테마",
                subtitle = "다크 모드 기본 · 라이트 모드 지원"
            )
            Spacer(modifier = Modifier.height(12.dp))
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf(
                    ThemePreference.SYSTEM to "시스템 설정",
                    ThemePreference.DARK to "다크 (기본)",
                    ThemePreference.LIGHT to "라이트"
                ).forEach { (pref, label) ->
                    val selected = state.themePreference == pref
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .background(
                                if (selected) palette.accentBlue.copy(alpha = 0.22f)
                                else palette.sliderTrack
                            )
                            .border(
                                1.dp,
                                if (selected) palette.accentBlue.copy(alpha = 0.7f) else palette.hairlineBorder,
                                RoundedCornerShape(12.dp)
                            )
                            .clickable { onSelectTheme(pref) }
                            .padding(horizontal = 14.dp, vertical = 9.dp)
                    ) {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelLarge,
                            color = if (selected) palette.textPrimary else palette.textSecondary
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TelemetryLine(label: String, value: String) {
    val palette = LocalStonePalette.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = palette.textSecondary,
            modifier = Modifier.weight(1f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Medium,
            color = palette.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun ProbeStatusRow(
    name: String,
    result: DiagnosticProbeResult,
    actionLabel: String,
    onTest: () -> Unit
) {
    val palette = LocalStonePalette.current
    val badgeColor = when (result.supported) {
        true -> palette.accentGreen
        false -> palette.accentRed
        null -> palette.textTertiary
    }
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = name,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                color = palette.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = result.detail,
                style = MaterialTheme.typography.labelSmall,
                color = badgeColor,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
        Spacer(modifier = Modifier.width(8.dp))
        OutlinedButton(
            onClick = onTest,
            shape = RoundedCornerShape(10.dp)
        ) {
            Text(actionLabel, style = MaterialTheme.typography.labelMedium)
        }
    }
}
