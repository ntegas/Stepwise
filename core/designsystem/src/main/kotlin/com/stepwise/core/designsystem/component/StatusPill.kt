package com.stepwise.core.designsystem.component

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import com.stepwise.core.designsystem.theme.StepwiseSpacing

/**
 * DESIGN_HANDOFF.md §3's small coloured label for a Goal/Habit's at-a-glance status
 * (Ahead/On track/Behind/Paused). Colour-agnostic by design - callers pass a
 * [StepwiseStatusColors][com.stepwise.core.designsystem.theme.StepwiseStatusColors] value
 * (or the default on-surface tint for a neutral status like "Paused"), since this module has no
 * `GoalStatus`/domain enum of its own to switch on (ARCHITECTURE.md §5).
 */
@Composable
fun StepwiseStatusPill(
    label: String,
    modifier: Modifier = Modifier,
    color: Color = MaterialTheme.colorScheme.onSurfaceVariant,
) {
    Text(
        text = label,
        style = MaterialTheme.typography.labelMedium,
        color = color,
        modifier =
            modifier
                .background(color.copy(alpha = 0.12f), MaterialTheme.shapes.medium)
                .padding(horizontal = StepwiseSpacing.small, vertical = StepwiseSpacing.extraSmall),
    )
}
