package com.pantech.stonemanager.ui.screens

import android.graphics.Color as AndroidColor
import android.widget.Toast
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pantech.stonemanager.StoneUiState
import com.pantech.stonemanager.bluetooth.ConnectionStatus
import com.pantech.stonemanager.data.ColorSlots
import com.pantech.stonemanager.protocol.AlertColorType
import com.pantech.stonemanager.protocol.MoodColorType
import com.pantech.stonemanager.protocol.WelcomeLightType
import com.pantech.stonemanager.ui.components.BrassPillSwitch
import com.pantech.stonemanager.ui.components.CardLabel
import com.pantech.stonemanager.ui.components.GlassCard
import com.pantech.stonemanager.ui.components.SoftButton
import com.pantech.stonemanager.ui.theme.LocalStonePalette
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * v2.2.3 — pure vivid hue sweep (S = 1, V = 1): 0° red at 3 o'clock, clockwise, matching `atan2`
 * on Android's y-down canvas. The rim is the same red / yellow / green / blue as `알람 라이팅`.
 */
private val HUE_SWEEP: List<Color> = listOf(0f, 60f, 120f, 180f, 240f, 300f, 360f).map { hue ->
    Color(AndroidColor.HSVToColor(floatArrayOf(hue, 1f, 1f)))
}

/** Colour disk radius as a fraction of the wheel box — leaves a thin paper rim inside it. */
private const val DISK_RADIUS_FRACTION = 0.485f

/**
 * 조명 tab (web `pane-ambient`): the full HSV colour disk, the 6 editable saved colour slots
 * underneath it (v2.2.1 — persisted in DataStore, tap applies / long-press or + − saves or clears),
 * the five built-in firmware patterns, and the hardware lighting effects: welcome lighting
 * (3 modes + welcome sound + 귀가 자동 웰컴) and alert lighting (7 colours).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MoodLampSection(
    state: StoneUiState,
    onPatternSelect: (MoodColorType) -> Unit,
    onColorChange: (Int, Int, Int, Boolean) -> Unit,
    onSaveColorSlot: (Int) -> Unit,
    onClearColorSlot: (Int) -> Unit,
    onUpdateNfcConfig: (enabled: Boolean, light: WelcomeLightType, soundEnabled: Boolean) -> Unit,
    onUpdateWelcomeHome: (Boolean) -> Unit,
    onTestWelcome: (WelcomeLightType) -> Unit,
    onTestAlert: (AlertColorType) -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalStonePalette.current
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    var selectedSlot by rememberSaveable { mutableStateOf(-1) }

    fun toast(text: String) {
        Toast.makeText(context, text, Toast.LENGTH_SHORT).show()
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Colour wheel card
        GlassCard(modifier = Modifier.fillMaxWidth(), contentPadding = 0.dp) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 16.dp, end = 16.dp, top = 24.dp, bottom = 20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                HsvWheel(
                    red = state.lampRed,
                    green = state.lampGreen,
                    blue = state.lampBlue,
                    modeLabel = if (state.lampOn) state.lampPattern.labelKo else "꺼짐",
                    onColorPreview = { r, g, b -> onColorChange(r, g, b, false) },
                    onColorCommit = { r, g, b -> onColorChange(r, g, b, true) }
                )

                SavedColorSlotsRow(
                    slots = state.savedColorSlots,
                    lampRed = state.lampRed,
                    lampGreen = state.lampGreen,
                    lampBlue = state.lampBlue,
                    selectedIndex = selectedSlot,
                    onTapSlot = { index ->
                        val rgb = ColorSlots.rgbOf(state.savedColorSlots.getOrNull(index))
                        selectedSlot = index
                        if (rgb != null) {
                            onColorChange(rgb.first, rgb.second, rgb.third, true)
                        }
                    },
                    onLongPressSlot = { index ->
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        onSaveColorSlot(index)
                        selectedSlot = index
                        toast("슬롯 ${index + 1}에 현재 색을 저장했어요")
                    },
                    onAdd = {
                        val target = if (selectedSlot in 0 until ColorSlots.COUNT) {
                            selectedSlot
                        } else {
                            state.savedColorSlots.indexOfFirst { it.isBlank() }
                        }
                        if (target < 0) {
                            toast("바꿀 슬롯을 먼저 선택해 주세요")
                        } else {
                            onSaveColorSlot(target)
                            selectedSlot = target
                            toast("슬롯 ${target + 1}에 현재 색을 저장했어요")
                        }
                    },
                    onRemove = {
                        val slot = selectedSlot
                        if (slot in 0 until ColorSlots.COUNT &&
                            !state.savedColorSlots.getOrNull(slot).isNullOrBlank()
                        ) {
                            onClearColorSlot(slot)
                            toast("슬롯 ${slot + 1}을 비웠어요")
                        } else {
                            toast("지울 슬롯을 먼저 선택해 주세요")
                        }
                    }
                )
                Text(
                    text = "점을 길게 누르면 현재 색이 저장돼요",
                    fontSize = 10.5.sp,
                    color = palette.faint
                )
            }
        }

        // Built-in 5 patterns
        GlassCard(modifier = Modifier.fillMaxWidth()) {
            CardLabel(title = "내장 조명 패턴", trailing = "5종")
            Spacer(modifier = Modifier.height(12.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(7.dp)
            ) {
                MoodColorType.entries.forEach { pattern ->
                    val selected = state.lampPattern == pattern
                    val shape = RoundedCornerShape(14.dp)
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(44.dp)
                            .clip(shape)
                            .background(if (selected) palette.sageSoft else palette.paper)
                            .border(1.dp, if (selected) palette.sage else palette.border, shape)
                            .clickable { onPatternSelect(pattern) },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = pattern.labelKo,
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = if (selected) palette.deepSage else palette.ink,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }
        }

        // 웰컴 라이팅 (하드웨어 웰컴 효과 3종 + 웰컴 사운드 + 귀가 자동 웰컴)
        GlassCard(modifier = Modifier.fillMaxWidth()) {
            CardLabel(title = "웰컴 라이팅", trailing = "3종")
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
                            if (state.connectionStatus == ConnectionStatus.CONNECTED) {
                                onTestWelcome(light)
                            } else {
                                // v2.2.1 — never play the preview chime while the STONE is offline.
                                toast("스톤이 연결된 상태에서만 미리 볼 수 있어요")
                            }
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
            Spacer(modifier = Modifier.height(12.dp))
            HorizontalDivider(color = palette.border)
            Spacer(modifier = Modifier.height(12.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "귀가 자동 웰컴",
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = palette.ink
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = "30분 이상 끊겼다가 다시 연결될 때 자동 실행",
                        fontSize = 11.sp,
                        lineHeight = 15.sp,
                        color = palette.muted
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                BrassPillSwitch(
                    checked = state.welcomeHomeEnabled,
                    onCheckedChange = onUpdateWelcomeHome,
                    contentDescription = "귀가 자동 웰컴"
                )
            }
        }

        // 알람 라이팅 (하드웨어 알림 색 7종)
        GlassCard(modifier = Modifier.fillMaxWidth()) {
            CardLabel(title = "알람 라이팅", trailing = "7색")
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
    }
}

/**
 * v2.2.3 — full HSV colour disk (replaces the old hue ring + hex hub): pure vivid hues around the
 * rim (S = 1, V = 1) fading to white at the centre (S = 0), with a tactile selector thumb that
 * shows the selected colour. No hex text: the thumb's angle is hue and its distance is saturation.
 */
@Composable
private fun HsvWheel(
    red: Int,
    green: Int,
    blue: Int,
    modeLabel: String,
    onColorPreview: (Int, Int, Int) -> Unit,
    onColorCommit: (Int, Int, Int) -> Unit
) {
    val palette = LocalStonePalette.current
    val lampColor = Color(red, green, blue)
    // Hue + saturation of the lamp colour (also exact for saved-slot colours) so the thumb sits where
    // the colour lives inside the disk. Neutral colours have saturation ≈ 0 and keep the thumb centred.
    val hsv = remember(red, green, blue) {
        FloatArray(3).also { AndroidColor.RGBToHSV(red, green, blue, it) }
    }
    val hue = hsv[0].coerceIn(0f, 360f)
    val sat = hsv[1].coerceIn(0f, 1f)
    var wheelPx by remember { mutableFloatStateOf(0f) }
    val diskRadiusPx = wheelPx * DISK_RADIUS_FRACTION
    val thumbInsetPx = with(LocalDensity.current) { 15.dp.toPx() }

    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        BoxWithConstraints(
            modifier = Modifier.fillMaxWidth(),
            contentAlignment = Alignment.Center
        ) {
            val wheelSize = minOf(296.dp, maxWidth * 0.78f)
            Box(
                modifier = Modifier
                    .size(wheelSize)
                    .onSizeChanged { wheelPx = it.width.toFloat().coerceAtLeast(0f) }
            ) {
                // Hanji paper rim + soft shadow under the disk
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .shadow(
                            elevation = 8.dp,
                            shape = CircleShape,
                            clip = false,
                            ambientColor = Color(0x3326211C),
                            spotColor = Color(0x3326211C)
                        )
                        .clip(CircleShape)
                        .background(palette.paper)
                )
                Canvas(
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(Unit) {
                            detectTapGestures { pos ->
                                val c = colorAt(pos, wheelPx)
                                onColorCommit(c[0], c[1], c[2])
                            }
                        }
                        .pointerInput(Unit) {
                            var last: IntArray? = null
                            detectDragGestures(
                                onDragStart = { pos ->
                                    last = colorAt(pos, wheelPx)
                                    last?.let { onColorPreview(it[0], it[1], it[2]) }
                                },
                                onDrag = { change, _ ->
                                    change.consume()
                                    val c = colorAt(change.position, wheelPx)
                                    last = c
                                    onColorPreview(c[0], c[1], c[2])
                                },
                                onDragEnd = {
                                    last?.let { onColorCommit(it[0], it[1], it[2]) }
                                },
                                onDragCancel = {
                                    last?.let { onColorCommit(it[0], it[1], it[2]) }
                                }
                            )
                        }
                ) {
                    val hub = Offset(size.width / 2f, size.height / 2f)
                    val radius = size.minDimension * DISK_RADIUS_FRACTION
                    // 1) Hues around the rim: pure vivid red → yellow → green → cyan → blue → magenta.
                    drawCircle(
                        brush = Brush.sweepGradient(colors = HUE_SWEEP, center = hub),
                        radius = radius,
                        center = hub
                    )
                    // 2) White at the centre fading to transparent at the rim → S = 0 in the centre, S = 1 at the rim.
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(Color.White, Color.Transparent),
                            center = hub,
                            radius = radius
                        ),
                        radius = radius,
                        center = hub
                    )
                    // 3) Crisp ink hairline on the rim.
                    drawCircle(
                        color = palette.ink.copy(alpha = 0.16f),
                        radius = radius,
                        center = hub,
                        style = Stroke(width = 1.dp.toPx())
                    )
                }

                // Tactile selector thumb: shows the picked colour, riding inside the disk at (hue, sat).
                val innerRadiusPx = (diskRadiusPx - thumbInsetPx).coerceAtLeast(0f)
                val thumbDistance = innerRadiusPx * sat
                val rad = Math.toRadians(hue.toDouble())
                Box(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .offset {
                            IntOffset(
                                (cos(rad) * thumbDistance).roundToInt(),
                                (sin(rad) * thumbDistance).roundToInt()
                            )
                        }
                        .size(32.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .size(32.dp)
                            .clip(CircleShape)
                            .border(1.dp, palette.ink.copy(alpha = 0.18f), CircleShape)
                    )
                    Box(
                        modifier = Modifier
                            .size(26.dp)
                            .shadow(
                                elevation = 6.dp,
                                shape = CircleShape,
                                clip = false,
                                ambientColor = Color(0x4026211C),
                                spotColor = Color(0x4026211C)
                            )
                            .clip(CircleShape)
                            .background(lampColor)
                            .border(3.dp, Color(0xFFFFFDF9), CircleShape)
                    )
                }
            }
        }
        Text(
            text = modeLabel,
            fontSize = 11.5.sp,
            color = palette.muted,
            maxLines = 1
        )
    }
}

/**
 * Maps a touch point on the full disk to HSV with V = 1: the pointer angle gives hue and the
 * distance from the centre (÷ disk radius, clamped to 0–1) gives saturation. The rim is pure vivid
 * colour, matching the hardware `알람 라이팅` swatches; the centre is white.
 */
private fun colorAt(pos: Offset, wheelPx: Float): IntArray {
    if (wheelPx <= 0f) return intArrayOf(255, 255, 255)
    val center = wheelPx / 2f
    val radius = (wheelPx * DISK_RADIUS_FRACTION).coerceAtLeast(1f)
    val dx = pos.x - center
    val dy = pos.y - center
    var hue = Math.toDegrees(atan2(dy.toDouble(), dx.toDouble())).toFloat()
    if (hue < 0f) hue += 360f
    val sat = (hypot(dx, dy) / radius).coerceIn(0f, 1f)
    val rgb = AndroidColor.HSVToColor(floatArrayOf(hue, sat, 1f))
    return intArrayOf(AndroidColor.red(rgb), AndroidColor.green(rgb), AndroidColor.blue(rgb))
}

/**
 * v2.2.1 — the six editable saved colour slots under the wheel.
 *
 * - Tap a filled slot → apply its colour to the wheel & speaker right away and select it.
 * - Tap an empty slot → select it (the + button then saves the current wheel colour there).
 * - Long-press any slot → save the current wheel colour into that slot.
 * - + / − buttons beside the dots → save into the selected slot (or the first empty one) / clear it.
 */
@Composable
private fun SavedColorSlotsRow(
    slots: List<String>,
    lampRed: Int,
    lampGreen: Int,
    lampBlue: Int,
    selectedIndex: Int,
    onTapSlot: (Int) -> Unit,
    onLongPressSlot: (Int) -> Unit,
    onAdd: () -> Unit,
    onRemove: () -> Unit
) {
    val palette = LocalStonePalette.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
            for (index in 0 until ColorSlots.COUNT) {
                val hex = slots.getOrNull(index).orEmpty()
                val rgb = ColorSlots.rgbOf(hex)
                val selected = selectedIndex == index
                val isCurrent = rgb != null &&
                    rgb.first == lampRed && rgb.second == lampGreen && rgb.third == lampBlue
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(CircleShape)
                        .then(
                            if (selected) {
                                Modifier.border(1.5.dp, palette.deepSage, CircleShape)
                            } else {
                                Modifier
                            }
                        )
                        .pointerInput(hex, selected) {
                            detectTapGestures(
                                onTap = { onTapSlot(index) },
                                onLongPress = { onLongPressSlot(index) }
                            )
                        }
                        .semantics {
                            contentDescription = if (rgb != null) {
                                "저장 색 ${index + 1}, #${hex.uppercase()}"
                            } else {
                                "빈 색 슬롯 ${index + 1}"
                            }
                        },
                    contentAlignment = Alignment.Center
                ) {
                    if (rgb != null) {
                        Box(
                            modifier = Modifier
                                .size(22.dp)
                                .clip(CircleShape)
                                .background(Color(rgb.first, rgb.second, rgb.third))
                                .border(
                                    width = if (isCurrent) 2.dp else 1.dp,
                                    color = if (isCurrent) palette.deepSage else palette.ink.copy(alpha = 0.2f),
                                    shape = CircleShape
                                )
                        )
                    } else {
                        Box(
                            modifier = Modifier
                                .size(22.dp)
                                .clip(CircleShape)
                                .background(palette.paper)
                                .border(1.dp, palette.ink.copy(alpha = 0.2f), CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Add,
                                contentDescription = null,
                                tint = palette.faint,
                                modifier = Modifier.size(12.dp)
                            )
                        }
                    }
                }
            }
        }
        Spacer(modifier = Modifier.width(6.dp))
        Box(
            modifier = Modifier
                .width(1.dp)
                .height(18.dp)
                .background(palette.border)
        )
        Spacer(modifier = Modifier.width(6.dp))
        SlotActionButton(
            icon = Icons.Rounded.Add,
            description = "현재 색을 선택한 슬롯에 저장",
            onClick = onAdd
        )
        Spacer(modifier = Modifier.width(4.dp))
        SlotActionButton(
            icon = Icons.Rounded.Remove,
            description = "선택한 슬롯 비우기",
            onClick = onRemove
        )
    }
}

@Composable
private fun SlotActionButton(
    icon: ImageVector,
    description: String,
    onClick: () -> Unit
) {
    val palette = LocalStonePalette.current
    Box(
        modifier = Modifier
            .size(28.dp)
            .clip(CircleShape)
            .background(palette.paper)
            .border(1.dp, palette.ink.copy(alpha = 0.22f), CircleShape)
            .clickable(onClick = onClick)
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = palette.ink.copy(alpha = 0.8f),
            modifier = Modifier.size(15.dp)
        )
    }
}
