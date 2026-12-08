@file:OptIn(ExperimentalMaterial3Api::class)

package com.stepwise.feature.tasksinbox

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.stepwise.core.designsystem.component.StepwiseCard
import com.stepwise.core.designsystem.component.StepwiseDialog
import com.stepwise.core.designsystem.component.StepwiseEmptyState
import com.stepwise.core.designsystem.component.StepwiseErrorState
import com.stepwise.core.designsystem.component.StepwiseLoadingState
import com.stepwise.core.designsystem.component.StepwiseTextButton
import com.stepwise.core.designsystem.component.StepwiseTopBar
import com.stepwise.core.designsystem.component.StepwiseTopBarAction
import com.stepwise.core.designsystem.theme.StepwiseSpacing
import com.stepwise.core.model.Task
import com.stepwise.core.model.TaskId
import com.stepwise.core.model.TaskStatus
import com.stepwise.core.designsystem.R as DesignSystemR

@Composable
fun TaskInboxRoute(
    onTaskClick: (TaskId) -> Unit,
    onAddTaskClick: () -> Unit,
    onBack: () -> Unit,
    viewModel: TaskInboxViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    Scaffold(
        topBar = {
            StepwiseTopBar(
                title = stringResource(R.string.inbox_title),
                navigationAction =
                    StepwiseTopBarAction(
                        icon = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = stringResource(R.string.inbox_back_content_description),
                        onClick = onBack,
                    ),
            )
        },
        floatingActionButton = {
            if (state !is TaskInboxUiState.SignedOut) {
                FloatingActionButton(onClick = onAddTaskClick) {
                    Icon(
                        imageVector = Icons.Filled.Add,
                        contentDescription = stringResource(R.string.inbox_add_content_description),
                    )
                }
            }
        },
    ) { padding ->
        TaskInboxScreen(
            state = state,
            onTaskClick = onTaskClick,
            onArchiveClicked = viewModel::onArchiveClicked,
            onDeleteClicked = viewModel::onDeleteClicked,
            onDeleteConfirmed = viewModel::onDeleteConfirmed,
            onDeleteDismissed = viewModel::onDeleteDismissed,
            modifier = Modifier.padding(padding),
        )
    }
}

@Composable
@Suppress("LongParameterList") // One callback per row action this screen offers - its own genuine surface.
fun TaskInboxScreen(
    state: TaskInboxUiState,
    onTaskClick: (TaskId) -> Unit,
    onArchiveClicked: (TaskId) -> Unit,
    onDeleteClicked: (TaskId) -> Unit,
    onDeleteConfirmed: () -> Unit,
    onDeleteDismissed: () -> Unit,
    modifier: Modifier = Modifier,
) {
    when (state) {
        is TaskInboxUiState.Loading -> {
            StepwiseLoadingState(modifier = modifier, label = stringResource(R.string.inbox_loading))
        }
        is TaskInboxUiState.SignedOut -> Unit
        is TaskInboxUiState.Error -> {
            StepwiseErrorState(modifier = modifier, message = stringResource(R.string.inbox_error_generic))
        }
        is TaskInboxUiState.Content -> {
            TaskInboxContent(
                state = state,
                onTaskClick = onTaskClick,
                onArchiveClicked = onArchiveClicked,
                onDeleteClicked = onDeleteClicked,
                onDeleteConfirmed = onDeleteConfirmed,
                onDeleteDismissed = onDeleteDismissed,
                modifier = modifier,
            )
        }
    }
}

@Composable
@Suppress("LongParameterList") // One callback per row action this screen offers - its own genuine surface.
private fun TaskInboxContent(
    state: TaskInboxUiState.Content,
    onTaskClick: (TaskId) -> Unit,
    onArchiveClicked: (TaskId) -> Unit,
    onDeleteClicked: (TaskId) -> Unit,
    onDeleteConfirmed: () -> Unit,
    onDeleteDismissed: () -> Unit,
    modifier: Modifier = Modifier,
) {
    if (state.tasks.isEmpty()) {
        StepwiseEmptyState(modifier = modifier, message = stringResource(R.string.inbox_empty))
    } else {
        LazyColumn(modifier = modifier.fillMaxSize().padding(StepwiseSpacing.medium)) {
            items(state.tasks, key = { it.task.id.value }) { (task, status) ->
                TaskRow(
                    task = task,
                    status = status,
                    onClick = { onTaskClick(task.id) },
                    onArchiveClicked = { onArchiveClicked(task.id) },
                    onDeleteClicked = { onDeleteClicked(task.id) },
                )
            }
        }
    }
    if (state.taskPendingDeleteId != null) {
        StepwiseDialog(
            title = stringResource(R.string.inbox_delete_confirm_title),
            text = stringResource(R.string.inbox_delete_confirm_message),
            confirmLabel = stringResource(R.string.inbox_delete_action),
            onConfirm = onDeleteConfirmed,
            onDismiss = onDeleteDismissed,
            dismissLabel = stringResource(R.string.inbox_cancel_action),
        )
    }
    // DEV-025 design review (HIGH): actionError was already tracked by the ViewModel but never
    // rendered here, so an Archive/Delete failure was a silent dead end - the same shape
    // GoalDetailScreen's own milestoneDeleteError already renders.
    if (state.actionError) {
        Text(
            text = stringResource(R.string.inbox_action_error),
            color = MaterialTheme.colorScheme.error,
            modifier = Modifier.padding(top = StepwiseSpacing.small),
        )
    }
}

@Composable
private fun TaskRow(
    task: Task,
    status: TaskStatus,
    onClick: () -> Unit,
    onArchiveClicked: () -> Unit,
    onDeleteClicked: () -> Unit,
) {
    StepwiseCard(
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(bottom = StepwiseSpacing.small)
                .clickable(onClick = onClick),
    ) {
        Column {
            Text(text = task.title, style = MaterialTheme.typography.titleMedium)
            val statusLabel =
                when (status) {
                    TaskStatus.DONE -> DesignSystemR.string.action_status_done
                    TaskStatus.PARTIAL -> DesignSystemR.string.action_status_partial
                    TaskStatus.NOT_DONE -> DesignSystemR.string.action_status_not_done
                }
            Text(text = stringResource(statusLabel), style = MaterialTheme.typography.bodySmall)
            Row(
                modifier = Modifier.fillMaxWidth().padding(top = StepwiseSpacing.extraSmall),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                StepwiseTextButton(text = stringResource(R.string.inbox_archive_action), onClick = onArchiveClicked)
                StepwiseTextButton(text = stringResource(R.string.inbox_delete_action), onClick = onDeleteClicked)
            }
        }
    }
}
