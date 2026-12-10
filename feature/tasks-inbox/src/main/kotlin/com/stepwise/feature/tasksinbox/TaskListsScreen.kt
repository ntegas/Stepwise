package com.stepwise.feature.tasksinbox

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.stepwise.core.common.toDisplayString
import com.stepwise.core.designsystem.component.StepwiseButton
import com.stepwise.core.designsystem.component.StepwiseErrorState
import com.stepwise.core.designsystem.component.StepwiseLoadingState
import com.stepwise.core.designsystem.component.StepwiseTextButton
import com.stepwise.core.designsystem.component.StepwiseTextField
import com.stepwise.core.designsystem.component.StepwiseTopBar
import com.stepwise.core.designsystem.component.StepwiseTopBarAction
import com.stepwise.core.designsystem.theme.StepwiseSpacing
import com.stepwise.core.model.ProjectId
import com.stepwise.core.model.TaskId
import com.stepwise.core.model.TaskStatus
import com.stepwise.core.model.TaskWithStatus
import com.stepwise.core.designsystem.R as DesignSystemR

@Composable
fun TaskListsRoute(
    onBack: () -> Unit,
    onInbox: () -> Unit,
    onList: (ProjectId) -> Unit,
    onTask: (TaskId) -> Unit,
) {
    val model: TaskListsViewModel = hiltViewModel()
    val state by model.state.collectAsStateWithLifecycle()
    val save by model.saveStatus.collectAsStateWithLifecycle()
    var adding by rememberSaveable { mutableStateOf(false) }
    val content = state as? TaskListsState.Content
    val title = content?.selected?.title ?: stringResource(R.string.task_lists_title)
    LaunchedEffect(save) {
        if (save == ListSaveState.SAVED) {
            adding = false
            model.clearSaveStatus()
        }
    }
    Scaffold(topBar = { TaskListsBar(title, onBack) }) { padding ->
        val modifier = Modifier.padding(padding)
        when (val current = state) {
            TaskListsState.Loading -> StepwiseLoadingState(modifier = modifier)
            TaskListsState.Unavailable ->
                StepwiseErrorState(message = stringResource(R.string.task_lists_error), modifier = modifier)
            is TaskListsState.Content -> TaskListsContent(current, onInbox, onList, onTask, { adding = true }, modifier)
        }
    }
    if (adding && content != null) {
        val list = content.selected == null
        AddListItemDialog(
            list = list,
            save = save,
            onSave = model::save,
            onDismiss = {
                adding = false
                model.clearSaveStatus()
            },
        )
    }
}

@Composable
@OptIn(ExperimentalMaterial3Api::class)
private fun TaskListsBar(
    title: String,
    onBack: () -> Unit,
) {
    StepwiseTopBar(
        title = title,
        navigationAction =
            StepwiseTopBarAction(
                Icons.AutoMirrored.Filled.ArrowBack,
                stringResource(R.string.inbox_back_content_description),
                onBack,
            ),
    )
}

@Composable
private fun TaskListsContent(
    content: TaskListsState.Content,
    onInbox: () -> Unit,
    onList: (ProjectId) -> Unit,
    onTask: (TaskId) -> Unit,
    onAdd: () -> Unit,
    modifier: Modifier,
) {
    LazyColumn(modifier = modifier.fillMaxSize().padding(horizontal = StepwiseSpacing.medium)) {
        if (content.selected == null) {
            item { ListTextRow(stringResource(R.string.inbox_title), onInbox) }
            items(content.lists, key = { it.id.value }) { list ->
                ListTextRow(list.title, onClick = { onList(list.id) })
            }
        } else {
            if (content.tasks.isEmpty()) item { Text(stringResource(R.string.task_list_empty)) }
            items(content.tasks, key = { it.task.id.value }) { row ->
                ListedTaskRow(row, repeating = row.task.id in content.recurring, onClick = { onTask(row.task.id) })
            }
        }
        item {
            val label = if (content.selected == null) R.string.task_lists_add else R.string.task_list_add_task
            StepwiseTextButton(text = stringResource(label), onClick = onAdd)
        }
    }
}

@Composable
private fun ListTextRow(
    title: String,
    onClick: () -> Unit,
) {
    Text(
        text = title,
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = StepwiseSpacing.medium),
        style = MaterialTheme.typography.titleMedium,
    )
}

@Composable
private fun ListedTaskRow(
    row: TaskWithStatus,
    repeating: Boolean,
    onClick: () -> Unit,
) {
    val status =
        when (row.status) {
            TaskStatus.DONE -> DesignSystemR.string.action_status_done
            TaskStatus.PARTIAL -> DesignSystemR.string.action_status_partial
            TaskStatus.NOT_DONE -> DesignSystemR.string.action_status_not_done
        }
    Column(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = StepwiseSpacing.small),
        verticalArrangement = Arrangement.spacedBy(StepwiseSpacing.extraSmall),
    ) {
        Text(row.task.title, style = MaterialTheme.typography.titleMedium)
        val date = row.task.date?.toDisplayString() ?: stringResource(R.string.task_list_no_date)
        val detail =
            if (repeating) {
                stringResource(R.string.task_list_repeating)
            } else {
                stringResource(R.string.task_list_row_detail, date, stringResource(status))
            }
        Text(detail)
    }
}

@Composable
private fun AddListItemDialog(
    list: Boolean,
    save: ListSaveState,
    onSave: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var title by rememberSaveable { mutableStateOf("") }
    val saving = save == ListSaveState.SAVING
    AlertDialog(
        onDismissRequest = { if (!saving) onDismiss() },
        title = { Text(stringResource(if (list) R.string.task_lists_add else R.string.task_list_add_task)) },
        text = {
            Column {
                StepwiseTextField(title, { title = it }, stringResource(R.string.task_list_name))
                if (save == ListSaveState.FAILED) Text(stringResource(R.string.task_list_save_failed))
            }
        },
        confirmButton = {
            StepwiseButton(
                text = stringResource(R.string.task_form_save),
                enabled = title.isNotBlank() && !saving,
                onClick = { onSave(title) },
            )
        },
        dismissButton = {
            StepwiseTextButton(
                text = stringResource(R.string.inbox_cancel_action),
                enabled = !saving,
                onClick = onDismiss,
            )
        },
    )
}
