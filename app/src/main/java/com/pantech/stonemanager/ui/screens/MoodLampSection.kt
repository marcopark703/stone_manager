package com.pantech.stonemanager.ui.screens

import androidx.compose.animation.animateColorAsState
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
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.pantech.stonemanager.StoneUiState
import com.pantech.stonemanager.protocol.MoodColorType
import com.pantech.stonemanager.ui.components.ColorDot
import com.pantech.stonemanager.ui.components.FullRgbColorPicker
import com.pantech.stonemanager.ui.components.GlassCard
import com.pantech.stonemanager.ui.components.SectionHeader
import com.pantech.stonemanager.ui.components.TactilePillSlider
import com.pantech.stonemanager.ui.theme.LocalStonePalette

private data class LampColorPreset(
    val name: String,
    val r: Int,
    val g: Int,
    val b: Int
)

private val LAMP_COLOR_PRESETS = listOf(
    LampColorPreset("웜 캔들", 255, 178, 102),
    LampColorPreset("일출 골드", 255, 138, 61),
    LampColorPreset("애플 레드", 255, 69, 58),
    LampColorPreset("오로라 그린", 48, 209, 88),
    LampColorPreset("딥 오션", 10, 132, 255),
    LampColorPreset("네온 라일락", 191, 90, 242),
    LampColorPreset("퓨어 화이트", 245, 247, 255)
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MoodLampSection(
    state: StoneUiState,
    onPowerToggle: (Boolean) -> Unit,
    onBrightnessChange: (Int, Boolean) -> Unit,
    onPatternSelect: (MoodColorType) -> Unit,
    onColorChange: (Int, Int, Int, Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalStonePalette.current
    val lampColor = Color(state.lampRed, state.lampGreen, state.lampBlue)

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Power + Brightness card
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
                            .background(
                                if (state.lampOn) lampColor.copy(alpha = 0.22f)
                                else palette.sliderTrack
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.PowerSettingsNew,
                            contentDescription = null,
                            tint = if (state.lampOn) lampColor else palette.textSecondary
                        )
                    }
                    Column {
                        Text(
                            text = "무드램프 전원",
                            style = MaterialTheme.typography.titleMedium,
                            color = palette.textPrimary
                        )
                        Text(
                            text = if (state.lampOn) "${state.lampPattern.labelKo} · ${state.lampBrightness}%" else "꺼짐",
                            style = MaterialTheme.typography.bodyMedium,
                            color = palette.textSecondary
                        )
                    }
                }
                Switch(
                    checked = state.lampOn,
                    onCheckedChange = onPowerToggle,
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = Color.White,
                        checkedTrackColor = palette.accentAmber
                    )
                )
            }

            Spacer(modifier = Modifier.height(16.dp))

            TactilePillSlider(
                value = state.lampBrightness,
                range = 1..100,
                label = "무드등 밝기",
                valueText = "${state.lampBrightness}%",
                icon = Icons.Rounded.Lightbulb,
                accentColor = if (state.lampOn) lampColor else palette.accentAmber,
                onValueChange = { onBrightnessChange(it, false) },
                onValueChangeFinished = { onBrightnessChange(it, true) }
            )
        }

        // 5 Patterns Card
        GlassCard {
            SectionHeader(
                title = "조명 패턴 (5종)",
                subtitle = "펌웨어 내장 패턴: SOLID / CANDLE / AURORA / SEA_WAVE / FIREFLY"
            )
            Spacer(modifier = Modifier.height(14.dp))
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                MoodColorType.entries.forEach { pattern ->
                    val selected = state.lampPattern == pattern
                    val chipBg by animateColorAsState(
                        targetValue = if (selected) lampColor.copy(alpha = 0.22f) else palette.sliderTrack,
                        label = "pattern_bg"
                    )
                    val borderColor by animateColorAsState(
                        targetValue = if (selected) lampColor.copy(alpha = 0.7f) else palette.hairlineBorder,
                        label = "pattern_border"
                    )
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(14.dp))
                            .background(chipBg)
                            .border(1.dp, borderColor, RoundedCornerShape(14.dp))
                            .clickable { onPatternSelect(pattern) }
                            .padding(horizontal = 14.dp, vertical = 10.dp)
                    ) {
                        Column {
                            Text(
                                text = pattern.labelKo,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                color = if (selected) palette.textPrimary else palette.textSecondary
                            )
                            Text(
                                text = pattern.name,
                                style = MaterialTheme.typography.labelSmall,
                                color = palette.textTertiary
                            )
                        }
                    }
                }
            }
        }

        // Full RGB Color Picker Card
        GlassCard {
            SectionHeader(
                title = "컬러 팔레트",
                subtitle = "단색(SOLID) 및 기본 색조 RGB 미세 조절",
                trailing = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Rounded.Palette,
                            contentDescription = null,
                            tint = lampColor,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "#%02X%02X%02X".format(state.lampRed, state.lampGreen, state.lampBlue),
                            style = MaterialTheme.typography.labelMedium,
                            color = palette.textSecondary
                        )
                    }
                }
            )
            Spacer(modifier = Modifier.height(14.dp))
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                LAMP_COLOR_PRESETS.forEach { preset ->
                    val isSelected = state.lampRed == preset.r &&
                        state.lampGreen == preset.g &&
                        state.lampBlue == preset.b
                    ColorDot(
                        color = Color(preset.r, preset.g, preset.b),
                        selected = isSelected,
                        onClick = { onColorChange(preset.r, preset.g, preset.b, true) }
                    )
                }
            }
            Spacer(modifier = Modifier.height(16.dp))
            FullRgbColorPicker(
                red = state.lampRed,
                green = state.lampGreen,
                blue = state.lampBlue,
                onColorPreview = { r, g, b -> onColorChange(r, g, b, false) },
                onColorCommit = { r, g, b -> onColorChange(r, g, b, true) }
            )
        }
    }
}
