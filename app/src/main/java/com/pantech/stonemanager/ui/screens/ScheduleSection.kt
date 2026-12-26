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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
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
import com.pantech.stonemanager.ui.components.BrassPillSwitch
import com.pantech.stonemanager.ui.components.ChipButton
import com.pantech.stonemanager.ui.components.GlassCard
import com.pantech.stonemanager.ui.components.PermissionWarningBanner
import com.pantech.stonemanager.ui.components.SoftButton
import com.pantech.stonemanager.ui.components.TintedButton
import com.pantech.stonemanager.ui.theme.LocalStonePalette
import kotlin.math.abs
import kotlin.math.ceil

private val SLEEP_PRESETS = listOf(15, 30, 45, 60)
private val WAKE_RAMPS = listOf(5, 10, 15)

/**
 * 타이머 tab (v2.2.1 copy pass): independent 수면 디밍 and 일출 기상 cards, each with its own
 * ON/OFF switch, one concise explanation line (restored after v2.2.0 felt too empty) and a single
 * inline live status line (30분 남음 · 밝기 76% / 07:00 대기 중, or 꺼짐). Final-ranked state/duration/
 * time chips, the wake ramp and the phone alarm ringtone picker stay as they were.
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

    val sleepStatusText = if (sleep.isActive) {
        "${sleepLeftMin}분 남음 · 밝기 ${state.lampBrightness}%"
    } else {
        "꺼짐"
    }
    val wakeStatusText = when {
        state.alarmEnabled && state.isAlarmRinging -> "일출 중 · 밝기 ${state.lampBrightness}%"
        state.alarmEnabled -> "$wakeTimeText 대기 중"
        else -> "꺼짐"
    }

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
            TimerCardHeader(
                title = "수면 디밍",
                description = "스톤 조명을 서서히 끄는 취침 타이머",
                status = sleepStatusText,
                active = sleep.isActive,
                checked = sleep.isActive,
                onCheckedChange = { on -> if (on) onStartSleep() else onCancelSleep() },
                contentDescription = "수면 디밍 켜기/끄기"
            )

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
        }

        // ── 일출 기상 ──
        GlassCard(modifier = Modifier.fillMaxWidth()) {
            TimerCardHeader(
                title = "일출 기상",
                description = "설정 시각 전부터 빛을 서서히 올리는 기상 알람",
                status = wakeStatusText,
                active = state.alarmEnabled,
                checked = state.alarmEnabled,
                onCheckedChange = { on ->
                    onUpdateAlarm(
                        on,
                        state.alarmHour,
                        state.alarmMinute,
                        rampSeconds,
                        state.alarmTargetBrightness,
                        state.alarmRingtoneUri
                    )
                },
                contentDescription = "일출 기상 켜기/끄기"
            )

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
                        text = "알람 벨소리",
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

/** Crisp card head: title + one concise description + one inline live status line on the left, ON/OFF switch on the right. */
@Composable
private fun TimerCardHeader(
    title: String,
    description: String,
    status: String,
    active: Boolean,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    contentDescription: String
) {
    val palette = LocalStonePalette.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Text(
                text = title,
                fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold,
                color = palette.ink,
                maxLines = 1
            )
            Text(
                text = description,
                fontSize = 11.5.sp,
                color = palette.muted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = status,
                fontSize = 12.sp,
                fontWeight = if (active) FontWeight.Medium else FontWeight.Normal,
                color = if (active) Color(0xFF3D4A35) else palette.muted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Spacer(modifier = Modifier.width(10.dp))
        BrassPillSwitch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            contentDescription = contentDescription
        )
    }
}
