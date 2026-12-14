@file:OptIn(ExperimentalMaterial3Api::class)

package com.stepwise.feature.tasksinbox

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.stepwise.core.designsystem.component.StepwiseCheckCircle
import com.stepwise.core.designsystem.component.StepwiseCheckState
import com.stepwise.core.designsystem.component.StepwiseDialog
import com.stepwise.core.designsystem.component.StepwiseEmptyState
import com.stepwise.core.designsystem.component.StepwiseErrorState
import com.stepwise.core.designsystem.component.StepwiseLoadingState
import com.stepwise.core.designsystem.component.StepwisePageHeader
import com.stepwise.core.designsystem.component.StepwisePanel
import com.stepwise.core.designsystem.component.StepwisePanelRow
import com.stepwise.core.designsystem.component.StepwiseTextButton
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
    onSearch: () -> Unit,
    onBack: () -> Unit,
    viewModel: TaskInboxViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    Scaffold(
        topBar = {
            StepwisePageHeader(
                title = stringResource(R.string.inbox_title),
                subtitle = stringResource(R.string.inbox_subtitle),
                actions =
                    listOf(
                        StepwiseTopBarAction(Icons.Filled.Search, stringResource(R.string.inbox_search), onSearch),
                    ),
                leading =
                    StepwiseTopBarAction(
                        icon = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = stringResource(R.string.inbox_back_content_description),
                        onClick = onBack,
                    ),
            )
        },
        floatingActionButton = {
            if (state !is TaskInboxUiState.SignedOut) {
                FloatingActionButton(
                    onClick = onAddTaskClick,
                    shape = CircleShape,
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                ) {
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
            onCaptureTitleChanged = viewModel::onCaptureTitleChanged,
            onCapture = viewModel::onCapture,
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
    onCaptureTitleChanged: (String) -> Unit = {},
    onCapture: () -> Unit = {},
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
                onCaptureTitleChanged = onCaptureTitleChanged,
                onCapture = onCapture,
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
    onCaptureTitleChanged: (String) -> Unit,
    onCapture: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxSize().padding(StepwiseSpacing.medium)) {
        InboxCapture(state, onCaptureTitleChanged, onCapture)
        if (state.actionError) {
            Text(
                text = stringResource(R.string.inbox_action_error),
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.padding(vertical = StepwiseSpacing.small),
            )
        }
        if (state.tasks.isEmpty()) {
            StepwiseEmptyState(modifier = Modifier.weight(1f), message = stringResource(R.string.inbox_empty))
        }
        LazyColumn(
            modifier = Modifier.fillMaxWidth().padding(top = StepwiseSpacing.small),
            contentPadding = PaddingValues(bottom = StepwiseSpacing.extraExtraLarge + StepwiseSpacing.extraLarge),
        ) {
            if (state.tasks.isNotEmpty()) {
                item {
                    Text(
                        text = stringResource(R.string.inbox_undated_count, state.tasks.size),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = StepwiseSpacing.small),
                    )
                }
            }
            itemsIndexed(state.tasks, key = { _, row -> row.task.id.value }) { index, (task, status) ->
                StepwisePanelRow(index == 0, index == state.tasks.lastIndex) {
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
}

@Composable
private fun InboxCapture(
    state: TaskInboxUiState.Content,
    onTitleChanged: (String) -> Unit,
    onCapture: () -> Unit,
) {
    StepwisePanel {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onCapture, enabled = state.captureTitle.isNotBlank() && !state.capturePending) {
                Icon(
                    Icons.Filled.Add,
                    stringResource(R.string.inbox_capture_action),
                    tint = MaterialTheme.colorScheme.primary,
                )
            }
            val hint = stringResource(R.string.inbox_capture_title)
            BasicTextField(
                value = state.captureTitle,
                onValueChange = onTitleChanged,
                singleLine = true,
                modifier =
                    Modifier
                        .weight(
                            1f,
                        ).semantics { contentDescription = hint }
                        .padding(vertical = StepwiseSpacing.medium),
                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                textStyle = MaterialTheme.typography.bodyLarge.copy(color = MaterialTheme.colorScheme.onSurface),
            ) { field ->
                Box {
                    if (state.captureTitle.isEmpty()) Text(hint, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    field()
                }
            }
        }
        if (state.captureError) {
            Text(
                stringResource(R.string.inbox_capture_error),
                color = MaterialTheme.colorScheme.error,
            )
        }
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
    var expanded by remember { mutableStateOf(false) }
    val (check, label) =
        when (status) {
            TaskStatus.DONE -> StepwiseCheckState.DONE to DesignSystemR.string.action_status_done
            TaskStatus.PARTIAL -> StepwiseCheckState.PARTIAL to DesignSystemR.string.action_status_partial
            TaskStatus.NOT_DONE -> StepwiseCheckState.IDLE to DesignSystemR.string.action_status_not_done
        }
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = StepwiseSpacing.extraSmall),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        StepwiseCheckCircle(check, onClick, stringResource(label))
        Text(task.title, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
        StepwiseTextButton(text = stringResource(R.string.inbox_schedule_action), onClick = onClick)
        Box {
            IconButton(onClick = { expanded = true }) {
                Icon(Icons.Filled.MoreVert, stringResource(R.string.inbox_options))
            }
            DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                DropdownMenuItem(text = { Text(stringResource(R.string.inbox_archive_action)) }, onClick = {
                    expanded = false
                    onArchiveClicked()
                })
                DropdownMenuItem(text = { Text(stringResource(R.string.inbox_delete_action)) }, onClick = {
                    expanded = false
                    onDeleteClicked()
                })
            }
        }
    }
}
