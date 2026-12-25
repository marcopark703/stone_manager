package com.pantech.stonemanager.ui.screens

import android.graphics.Color as AndroidColor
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.ColorUtils
import com.pantech.stonemanager.StoneUiState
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
import kotlin.math.roundToInt
import kotlin.math.sin

/** The 6 curated swatches from the web app's colour wheel card. */
private val SWATCHES: List<Triple<Int, Int, Int>> = listOf(
    Triple(255, 190, 115), // #FFBE73 웜 앰버
    Triple(255, 232, 200), // #FFE8C8 크림
    Triple(240, 126, 104), // #F07E68 코랄
    Triple(126, 192, 168), // #7EC0A8 세이지 민트
    Triple(118, 162, 238), // #76A2EE 스카이
    Triple(178, 142, 226)  // #B28EE2 라일락
)

private fun hsl(hue: Float, saturation: Float, lightness: Float): Color =
    Color(ColorUtils.HSLToColor(floatArrayOf(hue.coerceIn(0f, 360f), saturation, lightness)))

/** Hue ring sweep: 0° red at 3 o'clock, clockwise, matching `atan2` on Android's y-down canvas. */
private val HUE_SWEEP: List<Color> = listOf(
    hsl(0f, 0.88f, 0.63f),
    hsl(60f, 0.88f, 0.63f),
    hsl(120f, 0.88f, 0.63f),
    hsl(180f, 0.88f, 0.63f),
    hsl(240f, 0.88f, 0.63f),
    hsl(300f, 0.88f, 0.63f),
    hsl(360f, 0.88f, 0.63f)
)

/**
 * 조명 tab (web `pane-ambient`): the draggable circular HSV colour wheel, the 6 swatches, the
 * five built-in firmware patterns, and (v2.1.1) the hardware lighting effects: welcome lighting
 * (3 modes + welcome sound) and alert lighting (7 colours). No software colour animations and no
 * EQ / bass / 3D controls — both were removed from the web app and from the APK.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MoodLampSection(
    state: StoneUiState,
    onPatternSelect: (MoodColorType) -> Unit,
    onColorChange: (Int, Int, Int, Boolean) -> Unit,
    onUpdateNfcConfig: (enabled: Boolean, light: WelcomeLightType, soundEnabled: Boolean) -> Unit,
    onTestWelcome: (WelcomeLightType) -> Unit,
    onTestAlert: (AlertColorType) -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalStonePalette.current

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

                Row(horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                    SWATCHES.forEach { (r, g, b) ->
                        val swatch = Color(r, g, b)
                        val isSelected = state.lampRed == r && state.lampGreen == g && state.lampBlue == b
                        Box(
                            modifier = Modifier
                                .size(28.dp)
                                .clip(CircleShape)
                                .background(swatch)
                                .border(
                                    width = if (isSelected) 2.dp else 1.5.dp,
                                    color = if (isSelected) palette.deepSage else palette.ink.copy(alpha = 0.2f),
                                    shape = CircleShape
                                )
                                .clickable { onColorChange(r, g, b, true) }
                        )
                    }
                }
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

        // 웰컴 라이팅 (하드웨어 웰컴 효과 3종 + 웰컴 사운드)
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
 * Circular HSV hue wheel: a sweeping hue ring, a paper inner disc with the live hex + mode, and a
 * colour indicator dot that rides the ring at the current hue.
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
    val hsv = remember(red, green, blue) {
        FloatArray(3).also { AndroidColor.RGBToHSV(red, green, blue, it) }
    }
    val hue = if (hsv[1] < 0.05f || hsv[2] < 0.05f) 35f else hsv[0]
    var wheelPx by remember { mutableFloatStateOf(0f) }
    val hex = "#%02X%02X%02X".format(red, green, blue)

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
            Canvas(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(Unit) {
                        detectTapGestures { pos ->
                            colorAt(pos, wheelPx)?.let { onColorCommit(it[0], it[1], it[2]) }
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
                                if (c != null) {
                                    last = c
                                    onColorPreview(c[0], c[1], c[2])
                                }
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
                val outer = size.minDimension * 0.485f
                val inner = size.minDimension * 0.365f
                val mid = (outer + inner) / 2f
                val hub = Offset(size.width / 2f, size.height / 2f)
                drawCircle(
                    brush = Brush.sweepGradient(colors = HUE_SWEEP, center = hub),
                    radius = mid,
                    center = hub,
                    style = Stroke(width = outer - inner)
                )
                drawCircle(
                    color = palette.ink.copy(alpha = 0.22f),
                    radius = outer,
                    center = hub,
                    style = Stroke(width = 2.dp.toPx())
                )
                drawCircle(
                    color = palette.ink.copy(alpha = 0.22f),
                    radius = inner,
                    center = hub,
                    style = Stroke(width = 2.dp.toPx())
                )
            }

            // Inner paper disc: live hex + current mode
            Box(
                modifier = Modifier
                    .align(Alignment.Center)
                    .fillMaxSize(0.64f)
                    .clip(CircleShape)
                    .background(palette.paper)
                    .background(
                        Brush.radialGradient(
                            colorStops = arrayOf(
                                0f to lampColor.copy(alpha = 0.44f),
                                0.6f to lampColor.copy(alpha = 0.10f),
                                0.81f to Color.Transparent
                            )
                        )
                    )
                    .border(1.dp, palette.border, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = hex,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.7.sp,
                        color = palette.ink,
                        maxLines = 1
                    )
                    Text(
                        text = modeLabel,
                        fontSize = 12.sp,
                        color = palette.muted,
                        maxLines = 1
                    )
                }
            }

            // Live colour indicator dot on the ring
            val radiusPx = wheelPx * 0.425f
            val rad = Math.toRadians(hue.toDouble())
            Box(
                modifier = Modifier
                    .align(Alignment.Center)
                    .offset {
                        IntOffset(
                            (cos(rad) * radiusPx).roundToInt(),
                            (sin(rad) * radiusPx).roundToInt()
                        )
                    }
                    .size(28.dp)
                    .shadow(
                        elevation = 5.dp,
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

/** Maps a touch point on the wheel to the web app's `hsl(deg, 85%, 62%)` colour. */
private fun colorAt(pos: Offset, wheelPx: Float): IntArray? {
    if (wheelPx <= 0f) return null
    val center = wheelPx / 2f
    val dx = pos.x - center
    val dy = pos.y - center
    if (dx == 0f && dy == 0f) return null
    var deg = Math.toDegrees(atan2(dy.toDouble(), dx.toDouble())).toFloat()
    if (deg < 0f) deg += 360f
    val rgb = ColorUtils.HSLToColor(floatArrayOf(deg, 0.85f, 0.62f))
    return intArrayOf(AndroidColor.red(rgb), AndroidColor.green(rgb), AndroidColor.blue(rgb))
}
