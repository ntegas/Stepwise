package com.stepwise.feature.tasksinbox

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.Checkbox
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.stepwise.core.common.toDisplayString
import com.stepwise.core.designsystem.component.StepwiseButton
import com.stepwise.core.designsystem.component.StepwiseCard
import com.stepwise.core.designsystem.component.StepwiseDialog
import com.stepwise.core.designsystem.component.StepwiseErrorState
import com.stepwise.core.designsystem.component.StepwiseGroupedList
import com.stepwise.core.designsystem.component.StepwiseListRow
import com.stepwise.core.designsystem.component.StepwiseLoadingState
import com.stepwise.core.designsystem.component.StepwisePageHeader
import com.stepwise.core.designsystem.component.StepwisePanel
import com.stepwise.core.designsystem.component.StepwisePanelRow
import com.stepwise.core.designsystem.component.StepwiseTextButton
import com.stepwise.core.designsystem.component.StepwiseTextField
import com.stepwise.core.designsystem.component.StepwiseTopBarAction
import com.stepwise.core.designsystem.theme.StepwiseSpacing
import com.stepwise.core.model.ProjectId
import com.stepwise.core.model.TaskId
import com.stepwise.core.model.TaskStatus
import com.stepwise.core.model.TaskWithStatus
import com.stepwise.domain.usecase.isComplete
import com.stepwise.core.designsystem.R as DesignSystemR

@Composable
fun TaskListsRoute(
    onBack: () -> Unit,
    onInbox: () -> Unit,
    onList: (ProjectId) -> Unit,
    onTask: (TaskId) -> Unit,
    onToday: () -> Unit,
) {
    val model: TaskListsViewModel = hiltViewModel()
    val state by model.state.collectAsStateWithLifecycle()
    val save by model.saveStatus.collectAsStateWithLifecycle()
    var adding by rememberSaveable { mutableStateOf(false) }
    var selecting by rememberSaveable { mutableStateOf(false) }
    val content = state as? TaskListsState.Content
    val title = content?.selected?.title ?: stringResource(R.string.task_lists_title)
    LaunchedEffect(save) {
        if (save == ListSaveState.SAVED || save == ListSaveState.SCHEDULED) model.clearSaveStatus()
        if (save == ListSaveState.SAVED) adding = false
        if (save == ListSaveState.SCHEDULED) {
            selecting = false
            onToday()
        }
    }
    val backFromSelection = {
        if (save != ListSaveState.SAVING) {
            selecting = false
            model.clearSaveStatus()
        }
    }
    BackHandler(enabled = selecting, onBack = backFromSelection)
    val back = if (selecting) backFromSelection else onBack
    Scaffold(topBar = { TaskListsBar(title, back, content) { adding = true } }) { padding ->
        val modifier = Modifier.padding(padding)
        when (val current = state) {
            TaskListsState.Loading -> StepwiseLoadingState(modifier = modifier)
            TaskListsState.Unavailable ->
                StepwiseErrorState(message = stringResource(R.string.task_lists_error), modifier = modifier)
            is TaskListsState.Content ->
                if (selecting) {
                    ListTaskSelection(current, save, model::scheduleToday, modifier)
                } else {
                    TaskListsContent(
                        current,
                        onInbox,
                        onList,
                        onTask,
                        { adding = true },
                        { selecting = true },
                        modifier,
                    )
                }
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
    content: TaskListsState.Content?,
    create: () -> Unit,
) {
    val onNew = create.takeIf { content != null && content.selected == null }
    StepwisePageHeader(
        title = title,
        subtitle = if (onNew == null) null else stringResource(R.string.lists_about),
        actions =
            if (onNew ==
                null
            ) {
                emptyList()
            } else {
                listOf(StepwiseTopBarAction(Icons.Filled.Add, stringResource(R.string.task_lists_add), onNew))
            },
        leading =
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
    onSelect: () -> Unit,
    modifier: Modifier,
) {
    LazyColumn(modifier = modifier.fillMaxSize().padding(horizontal = StepwiseSpacing.medium)) {
        if (content.selected == null) {
            item {
                StepwiseGroupedList {
                    StepwiseListRow(stringResource(R.string.inbox_title), onInbox, isLast = true)
                }
            }
            if (content.lists.isEmpty()) {
                item {
                    Text(
                        text = stringResource(R.string.lists_empty),
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(top = StepwiseSpacing.small),
                    )
                }
            }
            listGroups(content, onList)
        } else {
            item { StepwisePanel { TaskListSummary(content, content.selected) } }
            item { StepwiseTextButton(text = stringResource(R.string.task_list_add_task), onClick = onAdd) }
            if (content.tasks.any { it.canSchedule(content.recurring) }) {
                item { StepwiseTextButton(text = stringResource(R.string.task_list_select), onClick = onSelect) }
            }
            if (content.tasks.isEmpty()) {
                item {
                    Text(
                        text = stringResource(R.string.task_list_empty),
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(top = StepwiseSpacing.small),
                    )
                }
            }
            items(content.tasks, key = { it.task.id.value }) { row ->
                ListedTaskRow(row, repeating = row.task.id in content.recurring, onClick = { onTask(row.task.id) })
            }
        }
    }
}

private fun LazyListScope.listGroups(
    content: TaskListsState.Content,
    onList: (ProjectId) -> Unit,
) {
    val (finished, active) = content.lists.partition { content.counts[it.id]?.isComplete == true }
    for ((label, lists) in listOf(R.string.lists_open to active, R.string.lists_completed to finished)) {
        if (lists.isEmpty()) continue
        item {
            Text(
                stringResource(label, lists.size),
                modifier = Modifier.padding(vertical = StepwiseSpacing.small),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        itemsIndexed(lists, key = { _, list -> list.id.value }) { index, list ->
            StepwisePanelRow(index == 0, index == lists.lastIndex) {
                TaskListSummary(content, list, onClick = { onList(list.id) })
            }
        }
    }
}

@Composable
private fun ListTaskSelection(
    content: TaskListsState.Content,
    save: ListSaveState,
    onSchedule: (Set<TaskId>) -> Unit,
    modifier: Modifier,
) {
    val candidates = content.tasks.filter { it.canSchedule(content.recurring) }
    var selected by rememberSaveable { mutableStateOf(emptyList<String>()) }
    val enabled = save != ListSaveState.SAVING
    LaunchedEffect(save) {
        if (save == ListSaveState.FAILED) selected = emptyList()
    }
    Column(modifier = modifier.fillMaxSize().padding(horizontal = StepwiseSpacing.medium)) {
        Text(
            stringResource(R.string.task_list_selection_count, selected.size, candidates.size),
            style = MaterialTheme.typography.titleMedium,
        )
        LazyColumn(modifier = Modifier.weight(1f)) {
            items(candidates, key = { it.task.id.value }) { row ->
                val id = row.task.id.value
                SelectableListTask(row.task.title, id in selected, enabled) { checked ->
                    selected = if (checked) selected + id else selected - id
                }
            }
        }
        if (save == ListSaveState.FAILED) Text(stringResource(R.string.task_list_schedule_failed))
        StepwiseButton(
            text = stringResource(R.string.task_list_today),
            modifier = Modifier.fillMaxWidth().padding(vertical = StepwiseSpacing.small),
            enabled = enabled && selected.isNotEmpty(),
            onClick = { onSchedule(selected.mapTo(mutableSetOf(), ::TaskId)) },
        )
    }
}

@Composable
private fun SelectableListTask(
    title: String,
    checked: Boolean,
    enabled: Boolean,
    onChange: (Boolean) -> Unit,
) {
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .toggleable(checked, enabled = enabled, role = Role.Checkbox, onValueChange = onChange)
                .padding(vertical = StepwiseSpacing.medium),
        horizontalArrangement = Arrangement.spacedBy(StepwiseSpacing.small),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Checkbox(checked, onCheckedChange = null, enabled = enabled)
        Text(title, style = MaterialTheme.typography.titleMedium)
    }
}

private fun TaskWithStatus.canSchedule(recurring: Set<TaskId>): Boolean =
    task.date == null && status != TaskStatus.DONE && task.id !in recurring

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
    StepwiseCard(
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(bottom = StepwiseSpacing.small)
                .clickable(onClick = onClick),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (!repeating) TaskRowMark(row, onClick)
            Column(verticalArrangement = Arrangement.spacedBy(StepwiseSpacing.extraSmall)) {
                Text(row.task.title, style = MaterialTheme.typography.titleMedium)
                val date = row.task.date?.toDisplayString() ?: stringResource(R.string.task_list_no_date)
                val detail =
                    if (repeating) {
                        stringResource(R.string.task_list_repeating)
                    } else {
                        stringResource(R.string.task_list_row_detail, date, stringResource(status))
                    }
                Text(detail, style = MaterialTheme.typography.bodySmall)
            }
        }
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
    StepwiseDialog(
        title = stringResource(if (list) R.string.task_lists_add else R.string.task_list_add_task),
        onDismiss = { if (!saving) onDismiss() },
        confirmLabel = stringResource(R.string.task_form_save),
        onConfirm = { onSave(title) },
        confirmEnabled = title.isNotBlank() && !saving,
        dismissLabel = stringResource(R.string.inbox_cancel_action),
        dismissEnabled = !saving,
        content = {
            Column {
                StepwiseTextField(title, { title = it }, stringResource(R.string.task_list_name))
                if (save == ListSaveState.FAILED) Text(stringResource(R.string.task_list_save_failed))
            }
        },
    )
}
