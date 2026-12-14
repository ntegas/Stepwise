package com.stepwise.core.designsystem.component

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import com.stepwise.core.designsystem.theme.StepwiseDesign
import com.stepwise.core.designsystem.theme.StepwiseSpacing

/**
 * DESIGN_HANDOFF.md §3's capsule segmented control (Цели/Сферы жизни; Неделя/Месяц/Год/Всё
 * время; День/Неделя/Месяц/Год) - a small, fixed set of mutually-exclusive options in one
 * continuous pill, as opposed to [StepwiseSingleSelectChipRow]'s scrollable row of separately
 * outlined chips (which stays the right shape for a long/variable-length list, e.g. Life Areas).
 * Generic over [T] for the same reason [StepwiseSingleSelectChipRow] is: this module depends on
 * nothing but Compose, so callers adapt their own domain/enum type via [optionLabel].
 */
@Composable
fun <T> StepwiseSegmentedControl(
    options: List<T>,
    selected: T,
    onSelectedChange: (T) -> Unit,
    optionLabel: (T) -> String,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceVariant,
    ) {
        Row(modifier = Modifier.selectableGroup().padding(StepwiseSpacing.extraSmall)) {
            options.forEach { option ->
                val isSelected = option == selected
                val background =
                    if (isSelected) {
                        MaterialTheme.colorScheme.surfaceContainerLow
                    } else {
                        MaterialTheme.colorScheme.surfaceVariant
                    }
                Box(
                    modifier =
                        Modifier
                            .weight(1f)
                            .selectable(selected = isSelected, role = Role.Tab) { onSelectedChange(option) }
                            .background(background, RoundedCornerShape(StepwiseSpacing.small))
                            .heightIn(min = StepwiseDesign.current.rhythm.segment)
                            .padding(vertical = StepwiseSpacing.small),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = optionLabel(option),
                        style = MaterialTheme.typography.labelMedium,
                        textAlign = TextAlign.Center,
                        color =
                            if (isSelected) {
                                MaterialTheme.colorScheme.onSurface
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                    )
                }
            }
        }
    }
}
