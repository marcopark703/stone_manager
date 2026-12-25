package com.pantech.stonemanager.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.pantech.stonemanager.ui.theme.LocalStonePalette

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
            .background(palette.fillSecondary)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            color = palette.accentAmber
        )
        Text(
            text = description,
            style = MaterialTheme.typography.bodyMedium,
            color = palette.textSecondary
        )
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            TintedButton(
                text = actionLabel,
                onClick = onAction,
                tint = palette.accentAmber
            )
            if (onSettings != null) {
                TintedButton(
                    text = "시스템 설정",
                    onClick = onSettings,
                    tint = palette.accentBlue
                )
            }
        }
    }
}
