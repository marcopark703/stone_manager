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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.unit.sp
import com.pantech.stonemanager.StoneUiState
import com.pantech.stonemanager.permissions.PermissionSnapshot
import com.pantech.stonemanager.permissions.StonePermissions
import com.pantech.stonemanager.ui.components.CardLabel
import com.pantech.stonemanager.ui.components.ChipButton
import com.pantech.stonemanager.ui.components.GlassCard
import com.pantech.stonemanager.ui.components.PermissionWarningBanner
import com.pantech.stonemanager.ui.components.PillActionButton
import com.pantech.stonemanager.ui.components.SoftButton
import com.pantech.stonemanager.ui.components.TintedButton
import com.pantech.stonemanager.ui.theme.LocalStonePalette
import kotlin.math.abs
import kotlin.math.ceil

private val SLEEP_PRESETS = listOf(15, 30, 45, 60)
private val WAKE_RAMPS = listOf(5, 10, 15)

/**
 * 타이머 tab (web `pane-timer`): independent 수면 디밍 and 일출 기상 sections that drive the STONE
 * lamp's hardware brightness only — no phone-screen dimming overlay. The two timers are fully
 * independent and both may be armed at the same time (the sleep coroutine and the AlarmManager
 * wake alarm do not cancel each other).
 *
 * The phone alarm ringtone picker from the native app is preserved: the selected alarm sound is
 * shown by its readable title and changed through `onPickRingtone` (TYPE_ALARM).
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ScheduleSection(
    state: StoneUiState,
    permissions: PermissionSnapshot,
    onUpdateAlarm: (enabled: Boolean, hour: Int, minute: Int, fadeSec: Int, targetBrightness: Int, ringtoneUri: String) -> Unit,
    onPickRingtone: () -> Unit,
    onDismissAlarm: () -> Unit,
    onUpdateSleepConfig: (minutes: Int, fadeSeconds: Int, autoDisconnect: Boolean) -> Unit,
    onStartSleep: () -> Unit,
    onCancelSleep: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalStonePalette.current
    val context = LocalContext.current
    var showTimePicker by remember { mutableStateOf(false) }

    val sleep = state.sleepTimer
    val sleepLeftMin = if (sleep.isActive) {
        ceil(sleep.remainingSeconds / 60.0).toInt().coerceAtLeast(1)
    } else {
        0
    }

    val rampMinutes = WAKE_RAMPS.minByOrNull { abs(it * 60 - state.alarmFadeSeconds) } ?: 10
    val rampSeconds = rampMinutes * 60
    val wakeTimeText = "%02d:%02d".format(state.alarmHour, state.alarmMinute)

    val ringtoneLabel = remember(state.alarmRingtoneUri) {
        val resolved = runCatching {
            val uri: Uri? = if (state.alarmRingtoneUri.isBlank()) {
                RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
            } else {
                Uri.parse(state.alarmRingtoneUri)
            }
            if (uri != null) RingtoneManager.getRingtone(context, uri)?.getTitle(context) else null
        }.getOrNull()?.takeIf { it.isNotBlank() }
        resolved ?: if (state.alarmRingtoneUri.isBlank()) "기본 알람 사운드" else "사용자 지정 알람음"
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

        // ── 수면 디밍 ──
        GlassCard(modifier = Modifier.fillMaxWidth()) {
            CardLabel(title = "🌙 수면 디밍", trailing = "스톤 조명만 서서히 소등")

            Spacer(modifier = Modifier.height(14.dp))

            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                SLEEP_PRESETS.forEach { presetMin ->
                    ChipButton(
                        label = "${presetMin}분",
                        selected = state.sleepMinutes == presetMin,
                        onClick = {
                            onUpdateSleepConfig(presetMin, state.sleepFadeSeconds, state.sleepAutoDisconnect)
                        }
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            Text(
                text = "이 기기 화면은 그대로 두고, 실제 스톤 무드등만 호박빛 → 딥레드 → 꺼짐 순서로 내려가요.",
                fontSize = 11.5.sp,
                lineHeight = 17.sp,
                color = palette.muted
            )

            Spacer(modifier = Modifier.height(14.dp))

            PillActionButton(
                text = if (sleep.isActive) "수면 디밍 중지 (${sleepLeftMin}분 남음)" else "수면 디밍 시작",
                onClick = { if (sleep.isActive) onCancelSleep() else onStartSleep() },
                filled = true
            )
        }

        // ── 일출 기상 ──
        GlassCard(modifier = Modifier.fillMaxWidth()) {
            CardLabel(title = "🌅 일출 기상", trailing = "스톤 조명만 서서히 점등")

            Spacer(modifier = Modifier.height(14.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "기상 시각",
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = palette.ink
                )
                val fieldShape = RoundedCornerShape(12.dp)
                Box(
                    modifier = Modifier
                        .clip(fieldShape)
                        .background(palette.paper)
                        .border(1.dp, palette.ink.copy(alpha = 0.28f), fieldShape)
                        .clickable { showTimePicker = true }
                        .padding(horizontal = 11.dp, vertical = 8.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = wakeTimeText,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = palette.ink
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                WAKE_RAMPS.forEach { minutes ->
                    ChipButton(
                        label = "${minutes}분 전",
                        selected = rampMinutes == minutes,
                        onClick = {
                            onUpdateAlarm(
                                state.alarmEnabled,
                                state.alarmHour,
                                state.alarmMinute,
                                minutes * 60,
                                state.alarmTargetBrightness,
                                state.alarmRingtoneUri
                            )
                        }
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Phone alarm ringtone picker (kept from the native app)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "기상 시각 알람 벨소리",
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = palette.ink
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = ringtoneLabel,
                        fontSize = 11.5.sp,
                        color = palette.muted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                SoftButton(
                    text = "변경",
                    onClick = onPickRingtone,
                    icon = Icons.Rounded.MusicNote
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            Text(
                text = "기상 전부터 스톤 무드등만 0% → 100% 따뜻한 아침빛으로 서서히 켜지고, 기상 시각에 선택한 벨소리가 울려요.",
                fontSize = 11.5.sp,
                lineHeight = 17.sp,
                color = palette.muted
            )

            if (state.isAlarmRinging) {
                Spacer(modifier = Modifier.height(12.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(palette.bad.copy(alpha = 0.10f))
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "일출 기상 진행 중",
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = palette.bad
                        )
                        Text(
                            text = "밝기 ${state.lampBrightness}%",
                            fontSize = 11.5.sp,
                            color = palette.muted
                        )
                    }
                    TintedButton(
                        text = "알람 끄기",
                        onClick = onDismissAlarm,
                        tint = palette.bad,
                        filled = true
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            PillActionButton(
                text = if (state.alarmEnabled) "일출 기상 예약 취소 ($wakeTimeText)" else "일출 기상 예약 켜기",
                onClick = {
                    onUpdateAlarm(
                        !state.alarmEnabled,
                        state.alarmHour,
                        state.alarmMinute,
                        rampSeconds,
                        state.alarmTargetBrightness,
                        state.alarmRingtoneUri
                    )
                },
                filled = false
            )
        }
    }

    if (showTimePicker) {
        val pickerState = rememberTimePickerState(
            initialHour = state.alarmHour,
            initialMinute = state.alarmMinute,
            is24Hour = true
        )
        AlertDialog(
            onDismissRequest = { showTimePicker = false },
            containerColor = palette.card,
            title = { Text("기상 시각", color = palette.ink) },
            text = {
                TimePicker(state = pickerState)
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onUpdateAlarm(
                            state.alarmEnabled,
                            pickerState.hour,
                            pickerState.minute,
                            rampSeconds,
                            state.alarmTargetBrightness,
                            state.alarmRingtoneUri
                        )
                        showTimePicker = false
                    }
                ) {
                    Text("저장", color = palette.sage)
                }
            },
            dismissButton = {
                TextButton(onClick = { showTimePicker = false }) {
                    Text("취소", color = palette.muted)
                }
            }
        )
    }
}
