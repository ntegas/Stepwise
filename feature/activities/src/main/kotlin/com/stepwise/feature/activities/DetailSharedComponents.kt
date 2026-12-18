@file:OptIn(ExperimentalMaterial3Api::class)

package com.stepwise.feature.activities

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import com.stepwise.core.common.toDisplayString
import com.stepwise.core.designsystem.component.StepwiseButton
import com.stepwise.core.designsystem.component.StepwiseCard
import com.stepwise.core.designsystem.component.StepwiseDivider
import com.stepwise.core.designsystem.component.StepwiseFilterChip
import com.stepwise.core.designsystem.component.StepwisePanel
import com.stepwise.core.designsystem.component.StepwiseSectionLabel
import com.stepwise.core.designsystem.component.StepwiseTextButton
import com.stepwise.core.designsystem.component.StepwiseTextField
import com.stepwise.core.designsystem.component.StepwiseTile
import com.stepwise.core.designsystem.theme.StepwiseDesign
import com.stepwise.core.designsystem.theme.StepwiseSpacing
import com.stepwise.core.model.ExecutionStatus
import com.stepwise.core.model.Goal
import com.stepwise.core.model.GoalActivityLink
import com.stepwise.core.model.GoalActivityLinkId
import com.stepwise.core.model.GoalId
import com.stepwise.core.model.Metric
import com.stepwise.core.model.MetricId
import com.stepwise.core.model.Session
import com.stepwise.core.model.SessionId

@Composable
internal fun GoalLinksSection(
    links: List<GoalActivityLink>,
    goals: List<Goal>,
    metrics: List<Metric>,
    onLinkGoalClicked: () -> Unit,
    onUnlinkClicked: (GoalActivityLinkId) -> Unit,
    onGoalClicked: (GoalId) -> Unit,
) {
    StepwiseSectionLabel(
        stringResource(R.string.detail_goal_links_header),
        Modifier.padding(top = StepwiseSpacing.large, bottom = StepwiseSpacing.small),
    )
    StepwisePanel(Modifier.fillMaxWidth()) {
        if (links.isEmpty()) {
            Text(
                stringResource(R.string.detail_goal_links_empty),
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.padding(StepwiseSpacing.medium),
            )
        }
        links.forEach { link ->
            GoalLinkRow(
                link = link,
                goalTitle = goals.firstOrNull { it.id == link.goalId }?.title,
                metricLabel = metrics.firstOrNull { it.id == link.metricId }?.displayLabel(),
                onUnlinkClicked = onUnlinkClicked,
                onGoalClicked = onGoalClicked,
            )
            StepwiseDivider()
        }
        StepwiseTextButton(
            text = stringResource(R.string.detail_link_goal_action),
            onClick = onLinkGoalClicked,
        )
    }
    if (links.isNotEmpty()) {
        Text(
            stringResource(R.string.linked_goals_hint),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = StepwiseSpacing.small),
        )
    }
}

// FB-D06 (design-alignment review finding): this row previously had no tap target at all onto
// its own linked Goal - confirmed by DESIGN_HANDOFF.md §5's nav map ("Activity -> Timer, History,
// GoalDetail, GoalForm"), the same "nowhere to go" pattern Today's Activity/Habit rows had before
// FB-D03's fix. Shared by both ActivityDetailScreen.kt and HabitDetailScreen.kt, so this one fix
// covers both.
@Composable
private fun GoalLinkRow(
    link: GoalActivityLink,
    goalTitle: String?,
    metricLabel: String?,
    onUnlinkClicked: (GoalActivityLinkId) -> Unit,
    onGoalClicked: (GoalId) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(start = StepwiseSpacing.small, top = StepwiseSpacing.extraSmall),
        horizontalArrangement = Arrangement.spacedBy(StepwiseSpacing.small),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            modifier = Modifier.weight(1f).clickable { onGoalClicked(link.goalId) },
            horizontalArrangement = Arrangement.spacedBy(StepwiseSpacing.small),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            StepwiseTile(Icons.Filled.Star, StepwiseDesign.current.palette.goal)
            Column {
                Text(
                    text = goalTitle ?: link.goalId.value,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.primary,
                )
                metricLabel?.let { Text(text = it, style = MaterialTheme.typography.bodySmall) }
            }
        }
        StepwiseTextButton(
            text = stringResource(R.string.detail_unlink_action),
            onClick = { onUnlinkClicked(link.id) },
        )
    }
}

@Composable
internal fun SessionHistorySection(
    sessions: List<Session>,
    onEditSessionClicked: (SessionId) -> Unit,
    onDeleteSessionClicked: (SessionId) -> Unit,
) {
    StepwiseSectionLabel(
        stringResource(R.string.detail_session_history_header),
        Modifier.padding(top = StepwiseSpacing.large, bottom = StepwiseSpacing.small),
    )
    val sorted = remember(sessions) { sessions.sortedByDescending { it.date.toEpochDays() } }
    if (sorted.isEmpty()) {
        Text(
            text = stringResource(R.string.detail_session_history_empty),
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.padding(top = StepwiseSpacing.small),
        )
    } else {
        StepwiseCard(modifier = Modifier.fillMaxWidth().padding(top = StepwiseSpacing.small)) {
            sorted.forEachIndexed { index, session ->
                if (index > 0) StepwiseDivider()
                SessionRow(
                    session = session,
                    onEditClicked = onEditSessionClicked,
                    onDeleteClicked = onDeleteSessionClicked,
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SessionRow(
    session: Session,
    onEditClicked: (SessionId) -> Unit,
    onDeleteClicked: (SessionId) -> Unit,
) {
    val date = session.date.toDisplayString()
    val editLabel = stringResource(R.string.session_edit_content_description, date)
    val deleteLabel = stringResource(R.string.session_delete_content_description, date)
    FlowRow(
        modifier = Modifier.fillMaxWidth().padding(vertical = StepwiseSpacing.extraSmall),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(modifier = Modifier.padding(end = StepwiseSpacing.small)) {
            Text(text = date, style = MaterialTheme.typography.titleMedium)
            Text(
                text = stringResource(executionStatusLabelRes(session.status)),
                style = MaterialTheme.typography.bodySmall,
            )
        }
        if (session.status == ExecutionStatus.IN_PROGRESS) return@FlowRow
        FlowRow {
            StepwiseTextButton(
                text = stringResource(R.string.session_edit_action),
                onClick = { onEditClicked(session.id) },
                modifier = Modifier.semantics { contentDescription = editLabel },
            )
            StepwiseTextButton(
                text = stringResource(R.string.session_delete_action),
                onClick = { onDeleteClicked(session.id) },
                modifier = Modifier.semantics { contentDescription = deleteLabel },
            )
        }
    }
}

internal fun executionStatusLabelRes(status: ExecutionStatus): Int =
    when (status) {
        ExecutionStatus.DONE -> R.string.execution_status_done
        ExecutionStatus.PARTIAL -> R.string.execution_status_partial
        ExecutionStatus.MISSED -> R.string.execution_status_missed
        ExecutionStatus.RESCHEDULED -> R.string.execution_status_rescheduled
        ExecutionStatus.IN_PROGRESS -> R.string.execution_status_in_progress
        ExecutionStatus.CANCELLED -> R.string.execution_status_cancelled
    }

@Composable
internal fun LinkGoalDialog(
    state: LinkGoalDialogState,
    goals: List<Goal>,
    metrics: List<Metric>,
    onGoalSelected: (GoalId) -> Unit,
    onMetricSelected: (MetricId) -> Unit,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.link_goal_dialog_title)) },
        text = {
            Column {
                Text(text = stringResource(R.string.link_goal_goal_label), style = MaterialTheme.typography.labelLarge)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(StepwiseSpacing.extraSmall)) {
                    items(goals, key = { it.id.value }) { goal ->
                        StepwiseFilterChip(
                            label = goal.title,
                            selected = state.selectedGoalId == goal.id,
                            onSelectedChange = { onGoalSelected(goal.id) },
                        )
                    }
                }
                Text(
                    text = stringResource(R.string.link_goal_metric_label),
                    style = MaterialTheme.typography.labelLarge,
                    modifier = Modifier.padding(top = StepwiseSpacing.small),
                )
                LazyRow(horizontalArrangement = Arrangement.spacedBy(StepwiseSpacing.extraSmall)) {
                    items(metrics, key = { it.id.value }) { metric ->
                        StepwiseFilterChip(
                            label = metric.displayLabel(),
                            selected = state.selectedMetricId == metric.id,
                            onSelectedChange = { onMetricSelected(metric.id) },
                        )
                    }
                }
                if (state.hasError) {
                    Text(
                        text = stringResource(R.string.link_goal_error_generic),
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.padding(top = StepwiseSpacing.small),
                    )
                }
            }
        },
        confirmButton = {
            StepwiseButton(
                text = stringResource(R.string.link_goal_save),
                onClick = onConfirm,
                enabled = !state.isSubmitting && state.selectedGoalId != null && state.selectedMetricId != null,
            )
        },
        dismissButton = {
            StepwiseTextButton(text = stringResource(R.string.link_goal_cancel), onClick = onDismiss)
        },
    )
}

/**
 * Shared confirm-before-acting shell for the two destructive-ish, single-tap-without-this-guard
 * actions this screen has (unlinking a Goal; deleting a Session) - DEV-018 review, user-flow +
 * design reviewers, HIGH: the first draft fired both immediately on tap, with no confirmation and
 * no undo.
 */
@Composable
internal fun ConfirmActionDialog(
    title: String,
    message: String,
    confirmLabel: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { Text(message) },
        confirmButton = { StepwiseTextButton(text = confirmLabel, onClick = onConfirm) },
        dismissButton = {
            StepwiseTextButton(text = stringResource(R.string.manual_entry_cancel), onClick = onDismiss)
        },
    )
}

/**
 * Corrects an already-logged Session's metric values - the UI half of "edit/delete recompute"
 * (`/docs/dev-plan-detailed.md` DEV-018's own completion check, DEV-018 review, HIGH: the first
 * draft had no edit/delete action anywhere, even though [EditSessionUseCase]/[DeleteSessionUseCase]
 * already existed since DEV-009). Only metric actual values are editable - [EditSessionCommand]
 * itself has no `status`/`date` field; those aren't what this dialog corrects.
 */
@Composable
internal fun EditSessionDialog(
    state: EditSessionDialogState,
    onMetricValueChanged: (MetricId, String) -> Unit,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.edit_session_dialog_title)) },
        text = {
            Column {
                when {
                    state.isLoading -> Text(stringResource(R.string.edit_session_loading))
                    state.metricInputs.isEmpty() -> Text(stringResource(R.string.edit_session_no_metrics))
                    else -> {
                        state.metricInputs.forEach { metricInput ->
                            StepwiseTextField(
                                value = metricInput.value,
                                onValueChange = { onMetricValueChanged(metricInput.metricId, it) },
                                label =
                                    if (metricInput.routineDuration) {
                                        stringResource(R.string.routine_duration_minutes)
                                    } else {
                                        metricInput.label
                                    },
                                isError = metricInput.error,
                                supportingText =
                                    when {
                                        metricInput.error -> stringResource(R.string.manual_entry_metric_invalid)
                                        metricInput.plannedDurationOnly ->
                                            stringResource(
                                                R.string.routine_duration_planned,
                                                metricInput.plannedValue?.toInt() ?: 0,
                                            )
                                        else -> null
                                    },
                                keyboardType = KeyboardType.Number,
                                modifier = Modifier.padding(top = StepwiseSpacing.small),
                            )
                        }
                    }
                }
                if (state.hasError) {
                    Text(
                        text = stringResource(R.string.edit_session_error_generic),
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.padding(top = StepwiseSpacing.small),
                    )
                }
            }
        },
        confirmButton = {
            StepwiseButton(
                text = stringResource(R.string.edit_session_save),
                onClick = onConfirm,
                enabled = !state.isLoading && !state.isSubmitting && state.metricInputs.isNotEmpty(),
            )
        },
        dismissButton = {
            StepwiseTextButton(text = stringResource(R.string.manual_entry_cancel), onClick = onDismiss)
        },
    )
}
