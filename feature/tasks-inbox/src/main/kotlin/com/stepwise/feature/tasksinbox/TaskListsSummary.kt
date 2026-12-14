package com.stepwise.feature.tasksinbox

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.stepwise.core.designsystem.component.StepwiseCard
import com.stepwise.core.designsystem.component.StepwiseLinearProgressIndicator
import com.stepwise.core.designsystem.theme.StepwiseSpacing
import com.stepwise.core.designsystem.theme.StepwiseStatusColors
import com.stepwise.core.model.Project
import com.stepwise.domain.usecase.TaskListCounts

internal val TaskListCounts.isComplete: Boolean
    get() = oneOff > 0 && done == oneOff && repeating == 0

@Composable
internal fun TaskListSummary(
    content: TaskListsState.Content,
    list: Project,
    onClick: (() -> Unit)? = null,
) {
    val counts = content.counts[list.id]
    val complete = counts?.isComplete == true
    val accent = if (complete) StepwiseStatusColors.success else MaterialTheme.colorScheme.primary
    val card = Modifier.fillMaxWidth().padding(bottom = StepwiseSpacing.small)
    StepwiseCard(modifier = if (onClick == null) card else card.clickable(onClick = onClick)) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(StepwiseSpacing.small),
        ) {
            Icon(
                imageVector = if (complete) Icons.Filled.Check else Icons.AutoMirrored.Filled.List,
                contentDescription = null,
                tint = accent,
                modifier =
                    Modifier
                        .background(accent.copy(alpha = ICON_BACKGROUND_ALPHA), MaterialTheme.shapes.small)
                        .padding(StepwiseSpacing.small),
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(StepwiseSpacing.extraSmall),
            ) {
                if (onClick != null) Text(list.title, style = MaterialTheme.typography.titleMedium)
                list.goalId?.let { content.goalTitles[it] }?.let { goal ->
                    Text(
                        stringResource(R.string.task_list_goal, goal),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                ListCompletion(counts, complete)
            }
            if (onClick != null) {
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null)
            }
        }
    }
}

@Composable
private fun ListCompletion(
    counts: TaskListCounts?,
    complete: Boolean,
) {
    if (counts == null) {
        Text(stringResource(R.string.task_list_empty), style = MaterialTheme.typography.bodySmall)
        return
    }
    if (counts.oneOff > 0) {
        val label = if (counts.repeating > 0) R.string.task_list_single_done else R.string.task_list_done
        Text(stringResource(label, counts.done, counts.oneOff), style = MaterialTheme.typography.bodyMedium)
        StepwiseLinearProgressIndicator(
            progress = counts.done.toFloat() / counts.oneOff,
            color = if (complete) StepwiseStatusColors.success else MaterialTheme.colorScheme.primary,
        )
    }
    if (counts.repeating > 0) {
        Text(
            stringResource(R.string.task_list_repeats, counts.repeating),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

private const val ICON_BACKGROUND_ALPHA = 0.12f
