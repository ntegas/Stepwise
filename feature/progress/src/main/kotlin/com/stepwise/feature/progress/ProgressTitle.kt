package com.stepwise.feature.progress

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.stepwise.core.designsystem.theme.StepwiseSpacing

@Composable
internal fun ProgressTitle(
    title: String,
    opensDetail: Boolean = true,
    trailing: String? = null,
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(text = title, modifier = Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
        if (trailing != null) {
            Text(
                trailing,
                modifier = Modifier.weight(1f, fill = false).padding(horizontal = StepwiseSpacing.small),
                style = MaterialTheme.typography.labelLarge,
            )
        }
        if (opensDetail) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
