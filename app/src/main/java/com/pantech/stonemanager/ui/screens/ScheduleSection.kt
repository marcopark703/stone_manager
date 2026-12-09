package com.pantech.stonemanager.ui.screens

import android.media.RingtoneManager
import android.net.Uri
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
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.NightsStay
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberTimePickerState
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.pantech.stonemanager.StoneUiState
import com.pantech.stonemanager.permissions.PermissionSnapshot
import com.pantech.stonemanager.permissions.StonePermissions
import com.pantech.stonemanager.ui.components.GlassCard
import com.pantech.stonemanager.ui.components.PermissionWarningBanner
import com.pantech.stonemanager.ui.components.SectionHeader
import com.pantech.stonemanager.ui.components.TactilePillSlider
import com.pantech.stonemanager.ui.theme.LocalStonePalette
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val SLEEP_PRESETS = listOf(15, 30, 45, 60, 90)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ScheduleSection(
    state: StoneUiState,
    permissions: PermissionSnapshot,
    onUpdateAlarm: (enabled: Boolean, hour: Int, minute: Int, fadeSec: Int, targetBrightness: Int, ringtoneUri: String) -> Unit,
    onPickRingtone: () -> Unit,
    onTestAlarm: () -> Unit,
    onDismissAlarm: () -> Unit,
    onUpdateSleepConfig: (minutes: Int, fadeSeconds: Int, autoDisconnect: Boolean) -> Unit,
    onStartSleep: () -> Unit,
    onCancelSleep: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalStonePalette.current
    val context = LocalContext.current
    var showTimePicker by remember { mutableStateOf(false) }

    val ringtoneLabel = remember(state.alarmRingtoneUri) {
        if (state.alarmRingtoneUri.isBlank()) {
            "기본 알람 사운드"
        } else {
            runCatching {
                RingtoneManager.getRingtone(context, Uri.parse(state.alarmRingtoneUri))
                    ?.getTitle(context)
            }.getOrNull() ?: "사용자 지정 알람음"
        }
    }

    val nextTriggerText = remember(state.nextAlarmTriggerMs, state.alarmEnabled) {
        val ms = state.nextAlarmTriggerMs
        if (!state.alarmEnabled || ms == null) {
            "예약 꺼짐"
        } else {
            val fmt = SimpleDateFormat("M/d (E) HH:mm", Locale.KOREAN)
            "다음 알람: ${fmt.format(Date(ms))}"
        }
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        if (!permissions.exactAlarmGranted) {
            PermissionWarningBanner(
                title = "정확한 알람 권한 필요",
                description = "설정한 시각에 정확히 스톤 블루투스 연결 및 무드등 점등을 실행하려면 '알람 및 리마인더' 권한이 필요합니다.",
                actionLabel = "권한 설정 열기",
                onAction = { StonePermissions.openExactAlarmSettings(context) }
            )
        }

        if (state.isAlarmRinging) {
            GlassCard(elevated = true) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "기상 알람 울리는 중",
                            style = MaterialTheme.typography.titleMedium,
                            color = palette.accentAmber
                        )
                        Text(
                            text = "무드등 서서히 점등 & 알람 사운드 재생 중",
                            style = MaterialTheme.typography.bodyMedium,
                            color = palette.textSecondary
                        )
                    }
                    Button(
                        onClick = onDismissAlarm,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = palette.accentRed,
                            contentColor = Color.White
                        ),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Text("알람 끄기", fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }

        // Wake Alarm Card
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
                            .background(palette.accentAmber.copy(alpha = 0.16f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Alarm,
                            contentDescription = null,
                            tint = palette.accentAmber
                        )
                    }
                    Column {
                        Text(
                            text = "자체 기상 알람",
                            style = MaterialTheme.typography.titleMedium,
                            color = palette.textPrimary
                        )
                        Text(
                            text = nextTriggerText,
                            style = MaterialTheme.typography.bodyMedium,
                            color = palette.textSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Switch(
                    checked = state.alarmEnabled,
                    onCheckedChange = { enabled ->
                        onUpdateAlarm(
                            enabled,
                            state.alarmHour,
                            state.alarmMinute,
                            state.alarmFadeSeconds,
                            state.alarmTargetBrightness,
                            state.alarmRingtoneUri
                        )
                    },
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = Color.White,
                        checkedTrackColor = palette.accentAmber
                    )
                )
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Large Apple-style clickable time readout
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(palette.sliderTrack)
                    .border(1.dp, palette.hairlineBorder, RoundedCornerShape(18.dp))
                    .clickable { showTimePicker = true }
                    .padding(horizontal = 18.dp, vertical = 14.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = if (state.alarmHour < 12) "오전" else "오후",
                        style = MaterialTheme.typography.labelLarge,
                        color = palette.textSecondary
                    )
                    val displayHour = when {
                        state.alarmHour == 0 -> 12
                        state.alarmHour > 12 -> state.alarmHour - 12
                        else -> state.alarmHour
                    }
                    Text(
                        text = "%d:%02d".format(displayHour, state.alarmMinute),
                        style = MaterialTheme.typography.headlineMedium,
                        color = palette.textPrimary
                    )
                }
                Text(
                    text = "시각 변경",
                    style = MaterialTheme.typography.labelLarge,
                    color = palette.accentBlue
                )
            }

            Spacer(modifier = Modifier.height(14.dp))

            TactilePillSlider(
                value = state.alarmFadeSeconds,
                range = 5..120,
                label = "서서히 점등 시간 (선라이즈)",
                valueText = "${state.alarmFadeSeconds}초",
                icon = Icons.Rounded.Timer,
                accentColor = palette.accentAmber,
                onValueChange = {
                    onUpdateAlarm(
                        state.alarmEnabled,
                        state.alarmHour,
                        state.alarmMinute,
                        it,
                        state.alarmTargetBrightness,
                        state.alarmRingtoneUri
                    )
                },
                onValueChangeFinished = {
                    onUpdateAlarm(
                        state.alarmEnabled,
                        state.alarmHour,
                        state.alarmMinute,
                        it,
                        state.alarmTargetBrightness,
                        state.alarmRingtoneUri
                    )
                }
            )

            Spacer(modifier = Modifier.height(10.dp))

            TactilePillSlider(
                value = state.alarmTargetBrightness,
                range = 20..100,
                label = "목표 무드등 밝기",
                valueText = "${state.alarmTargetBrightness}%",
                icon = Icons.Rounded.Lightbulb,
                accentColor = palette.accentAmber,
                onValueChange = {
                    onUpdateAlarm(
                        state.alarmEnabled,
                        state.alarmHour,
                        state.alarmMinute,
                        state.alarmFadeSeconds,
                        it,
                        state.alarmRingtoneUri
                    )
                },
                onValueChangeFinished = {
                    onUpdateAlarm(
                        state.alarmEnabled,
                        state.alarmHour,
                        state.alarmMinute,
                        state.alarmFadeSeconds,
                        it,
                        state.alarmRingtoneUri
                    )
                }
            )

            Spacer(modifier = Modifier.height(14.dp))
            HorizontalDivider(color = palette.divider)
            Spacer(modifier = Modifier.height(12.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedButton(
                    onClick = onPickRingtone,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.MusicNote,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = ringtoneLabel,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                OutlinedButton(
                    onClick = onTestAlarm,
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Text("테스트")
                }
            }
        }

        // Sleep Timer Card
        GlassCard {
            val sleep = state.sleepTimer
            SectionHeader(
                title = "취침 예약 타이머",
                subtitle = "종료 전 스톤 볼륨·무드등 밝기를 부드럽게 페이드아웃 후 소등",
                trailing = {
                    Icon(
                        imageVector = Icons.Rounded.NightsStay,
                        contentDescription = null,
                        tint = palette.accentBlue
                    )
                }
            )

            Spacer(modifier = Modifier.height(14.dp))

            if (sleep.isActive) {
                val mins = sleep.remainingSeconds / 60
                val secs = sleep.remainingSeconds % 60
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(18.dp))
                        .background(palette.accentBlue.copy(alpha = 0.14f))
                        .border(1.dp, palette.accentBlue.copy(alpha = 0.35f), RoundedCornerShape(18.dp))
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = if (sleep.isFadingOut) "페이드아웃 진행 중" else "취침 타이머 작동 중",
                            style = MaterialTheme.typography.labelLarge,
                            color = palette.accentBlue
                        )
                        Text(
                            text = "%02d:%02d 남음".format(mins, secs),
                            style = MaterialTheme.typography.headlineMedium,
                            color = palette.textPrimary
                        )
                    }
                    Button(
                        onClick = onCancelSleep,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = palette.accentRed,
                            contentColor = Color.White
                        ),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Stop,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("취소")
                    }
                }
                Spacer(modifier = Modifier.height(12.dp))
            }

            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                SLEEP_PRESETS.forEach { presetMin ->
                    val selected = state.sleepMinutes == presetMin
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
                                onUpdateSleepConfig(
                                    presetMin,
                                    state.sleepFadeSeconds,
                                    state.sleepAutoDisconnect
                                )
                            }
                            .padding(horizontal = 14.dp, vertical = 9.dp)
                    ) {
                        Text(
                            text = "${presetMin}분",
                            style = MaterialTheme.typography.labelLarge,
                            color = if (selected) palette.textPrimary else palette.textSecondary
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            TactilePillSlider(
                value = state.sleepFadeSeconds,
                range = 5..60,
                label = "종료 전 페이드아웃",
                valueText = "${state.sleepFadeSeconds}초",
                icon = Icons.Rounded.Timer,
                accentColor = palette.accentBlue,
                onValueChange = {
                    onUpdateSleepConfig(state.sleepMinutes, it, state.sleepAutoDisconnect)
                },
                onValueChangeFinished = {
                    onUpdateSleepConfig(state.sleepMinutes, it, state.sleepAutoDisconnect)
                }
            )

            Spacer(modifier = Modifier.height(12.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "소등 후 블루투스 연결 자동 종료",
                        style = MaterialTheme.typography.bodyLarge,
                        color = palette.textPrimary
                    )
                    Text(
                        text = "무드등 Off 및 볼륨 0 페이드 후 SPP 세션 해제",
                        style = MaterialTheme.typography.bodyMedium,
                        color = palette.textSecondary
                    )
                }
                Switch(
                    checked = state.sleepAutoDisconnect,
                    onCheckedChange = {
                        onUpdateSleepConfig(state.sleepMinutes, state.sleepFadeSeconds, it)
                    },
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = Color.White,
                        checkedTrackColor = palette.accentBlue
                    )
                )
            }

            if (!sleep.isActive) {
                Spacer(modifier = Modifier.height(14.dp))
                Button(
                    onClick = onStartSleep,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = palette.accentBlue,
                        contentColor = Color.White
                    ),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(
                        imageVector = Icons.Rounded.PlayArrow,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("${state.sleepMinutes}분 취침 타이머 시작", fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }

    if (showTimePicker) {
        val pickerState = rememberTimePickerState(
            initialHour = state.alarmHour,
            initialMinute = state.alarmMinute,
            is24Hour = false
        )
        AlertDialog(
            onDismissRequest = { showTimePicker = false },
            containerColor = palette.cardGlassElevated,
            title = { Text("기상 알람 시각", color = palette.textPrimary) },
            text = {
                TimePicker(state = pickerState)
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onUpdateAlarm(
                            true,
                            pickerState.hour,
                            pickerState.minute,
                            state.alarmFadeSeconds,
                            state.alarmTargetBrightness,
                            state.alarmRingtoneUri
                        )
                        showTimePicker = false
                    }
                ) {
                    Text("저장", color = palette.accentBlue)
                }
            },
            dismissButton = {
                TextButton(onClick = { showTimePicker = false }) {
                    Text("취소", color = palette.textSecondary)
                }
            }
        )
    }
}
