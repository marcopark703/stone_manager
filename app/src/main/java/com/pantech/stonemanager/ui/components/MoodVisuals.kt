package com.pantech.stonemanager.ui.components

import androidx.compose.ui.graphics.Color
import com.pantech.stonemanager.protocol.MoodColorType

/**
 * One signature colour per built-in pattern.
 *
 * The firmware animates CANDLE / AURORA / SEA_WAVE / FIREFLY itself and never reports which colour
 * it is showing, so the UI needs a fixed stand-in: the dot on a pattern tile and the glow of the hub
 * card both use this, and SOLID simply shows the user's own colour.
 */
fun MoodColorType.signatureColor(userColor: Color): Color = when (this) {
    MoodColorType.SOLID -> userColor
    MoodColorType.CANDLE -> Color(0xFFFFB060)
    MoodColorType.AURORA -> Color(0xFF4BE3B0)
    MoodColorType.SEA_WAVE -> Color(0xFF29A8FF)
    MoodColorType.FIREFLY -> Color(0xFFD6E676)
}
