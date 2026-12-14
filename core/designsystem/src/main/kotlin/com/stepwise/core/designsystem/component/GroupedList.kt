package com.stepwise.core.designsystem.component

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.stepwise.core.designsystem.theme.StepwiseSpacing

/**
 * DESIGN_HANDOFF.md §3's grouped-list shape (an iOS-settings-style card of rows with inset
 * dividers) for Settings/library-style screens, on top of [StepwiseCard] rather than a new
 * card chrome (DEVELOPMENT_PROTOCOL.md's "one shape, not two" rule).
 */
@Composable
fun StepwiseGroupedList(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    StepwiseCard(modifier = modifier) {
        Column(content = { content() })
    }
}

/**
 * One row inside a [StepwiseGroupedList] — a leading label, an optional trailing value, and
 * an optional chevron for rows that navigate elsewhere. [isLast] skips the row's own bottom
 * divider so the group doesn't double up with [StepwiseGroupedList]'s own card edge.
 */
@Composable
fun StepwiseListRow(
    label: String,
    onClick: (() -> Unit)?,
    modifier: Modifier = Modifier,
    trailingValue: String? = null,
    showChevron: Boolean = onClick != null,
    isLast: Boolean = false,
) {
    Column(modifier = modifier) {
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .let { if (onClick != null) it.clickable(onClick = onClick) else it }
                    .padding(horizontal = StepwiseSpacing.medium, vertical = StepwiseSpacing.medium),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(text = label, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
            Row(
                modifier = Modifier.padding(start = StepwiseSpacing.small),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (trailingValue != null) {
                    Text(
                        text = trailingValue,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (showChevron) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
        if (!isLast) {
            HorizontalDivider(
                modifier = Modifier.padding(start = StepwiseSpacing.medium),
                color = MaterialTheme.colorScheme.outlineVariant,
            )
        }
    }
}
