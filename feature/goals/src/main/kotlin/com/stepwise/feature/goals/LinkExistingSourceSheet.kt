package com.stepwise.feature.goals

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.stepwise.core.designsystem.component.StepwiseBottomSheet
import com.stepwise.core.designsystem.component.StepwiseDialog
import com.stepwise.core.designsystem.component.StepwiseFilterChip
import com.stepwise.core.designsystem.component.StepwisePanelRow
import com.stepwise.core.designsystem.component.StepwiseSectionLabel
import com.stepwise.core.designsystem.theme.StepwiseIconSize
import com.stepwise.core.designsystem.theme.StepwiseSpacing
import com.stepwise.core.model.ExecutableKind
import com.stepwise.core.model.Metric
import com.stepwise.core.model.MetricId

/**
 * NAVIGATION_FIX_PROMPTS.md Block 3 (D16) - the "link an existing Action/Activity/Habit" shell,
 * built on [StepwiseBottomSheet] (already reused 3 other places) rather than a new one-off
 * `ModalBottomSheet` call per the prompt's own instruction. Deliberately **reuses only the visual
 * shell**: the candidate lists, their empty-state text, and what happens on selection are all
 * caller-supplied data/callbacks, never decided inside this composable - the prompt's own warning
 * against "один универсальный селектор, который сам решает, что показывать" (a selector choosing
 * what counts as a source would hide Goal-specific business rules a future "pick an existing Task
 * for a List" caller must not inherit).
 */
@Composable
internal fun LinkExistingSourceSheet(
    state: LinkExistingState,
    onCandidateSelected: (LinkExistingCandidate) -> Unit,
    onDismiss: () -> Unit,
) {
    StepwiseBottomSheet(onDismiss = onDismiss, expanded = true) {
        Column(
            modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(StepwiseSpacing.small),
        ) {
            Text(stringResource(R.string.goal_link_existing_title), style = MaterialTheme.typography.headlineSmall)
            when {
                state.isLoadingCandidates -> {
                    Box(
                        modifier = Modifier.fillMaxWidth().padding(StepwiseSpacing.medium),
                        contentAlignment = Alignment.Center,
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(StepwiseIconSize.large))
                    }
                }
                state.tasks.isEmpty() && state.activities.isEmpty() && state.habits.isEmpty() -> {
                    Text(
                        text = stringResource(R.string.goal_link_existing_empty),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = StepwiseSpacing.small),
                    )
                }
                else -> {
                    LinkExistingSection(
                        header = stringResource(R.string.goal_link_existing_tasks_header),
                        candidates = state.tasks,
                        enabled = !state.isSubmitting,
                        onCandidateSelected = onCandidateSelected,
                    )
                    LinkExistingSection(
                        header = stringResource(R.string.goal_link_existing_activities_header),
                        candidates = state.activities + state.habits,
                        enabled = !state.isSubmitting,
                        showKindCaption = true,
                        onCandidateSelected = onCandidateSelected,
                    )
                }
            }
            if (state.hasError) {
                Text(
                    text = stringResource(R.string.goal_link_existing_error),
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        }
    }
}

@Composable
private fun LinkExistingSection(
    header: String,
    candidates: List<LinkExistingCandidate>,
    enabled: Boolean,
    onCandidateSelected: (LinkExistingCandidate) -> Unit,
    showKindCaption: Boolean = false,
) {
    if (candidates.isEmpty()) return
    StepwiseSectionLabel(header, Modifier.padding(top = StepwiseSpacing.small))
    Column {
        candidates.forEachIndexed { index, candidate ->
            StepwisePanelRow(
                first = index == 0,
                last = index == candidates.lastIndex,
                modifier =
                    Modifier.fillMaxWidth().clickable(enabled = enabled) { onCandidateSelected(candidate) },
            ) {
                Column(modifier = Modifier.padding(StepwiseSpacing.medium)) {
                    Text(text = candidate.title, style = MaterialTheme.typography.bodyLarge)
                    if (showKindCaption) {
                        Text(
                            text = stringResource(candidate.kind.labelRes()),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}

private fun ExecutableKind.labelRes(): Int =
    when (this) {
        ExecutableKind.ACTIVITY -> R.string.goal_source_activity
        ExecutableKind.HABIT -> R.string.goal_source_habit
        ExecutableKind.TASK -> R.string.goal_source_task
    }

/**
 * A Task skips this step entirely - only an Activity/Habit needs a Metric choice to form a
 * [com.stepwise.core.model.GoalActivityLink].
 */
@Composable
internal fun LinkExistingMetricDialog(
    state: LinkExistingMetricPickerState,
    onMetricSelected: (MetricId) -> Unit,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    StepwiseDialog(
        title = stringResource(R.string.goal_link_existing_metric_title, state.sourceTitle),
        confirmLabel = stringResource(R.string.goal_link_existing_metric_confirm),
        dismissLabel = stringResource(R.string.goal_link_existing_metric_cancel),
        confirmEnabled = !state.isSubmitting && state.selectedMetricId != null,
        dismissEnabled = !state.isSubmitting,
        onConfirm = onConfirm,
        onDismiss = onDismiss,
        text = if (state.hasError) stringResource(R.string.goal_link_existing_metric_error) else null,
        content = {
            Column(verticalArrangement = Arrangement.spacedBy(StepwiseSpacing.extraSmall)) {
                state.metrics.forEach { metric ->
                    StepwiseFilterChip(
                        label = metric.displayLabel(),
                        selected = state.selectedMetricId == metric.id,
                        enabled = !state.isSubmitting,
                        onSelectedChange = { onMetricSelected(metric.id) },
                    )
                }
            }
        },
    )
}

private fun Metric.displayLabel(): String = "$key ($canonicalUnit)"

/**
 * [LinkExistingSourceSheet] and its follow-up [LinkExistingMetricDialog], the latter shown only
 * once a source is picked.
 */
@Composable
internal fun LinkExistingDialogs(
    state: GoalDetailUiState.Content,
    actions: LinkExistingActions,
) {
    val linkExisting = state.linkExisting ?: return
    LinkExistingSourceSheet(
        state = linkExisting,
        onCandidateSelected = actions.onCandidateSelected,
        onDismiss = actions.onDismiss,
    )
    linkExisting.metricPicker?.let { picker ->
        LinkExistingMetricDialog(
            state = picker,
            onMetricSelected = actions.onMetricSelected,
            onConfirm = actions.onConfirmMetric,
            onDismiss = actions.onMetricPickerDismiss,
        )
    }
}
