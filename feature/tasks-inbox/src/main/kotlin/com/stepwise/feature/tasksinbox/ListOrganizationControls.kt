package com.stepwise.feature.tasksinbox

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import com.stepwise.core.designsystem.component.StepwiseDialog
import com.stepwise.core.designsystem.component.StepwiseErrorState
import com.stepwise.core.designsystem.component.StepwiseLoadingState
import com.stepwise.core.designsystem.component.StepwisePanel
import com.stepwise.core.designsystem.component.StepwiseTextButton
import com.stepwise.core.designsystem.component.StepwiseTextField
import com.stepwise.core.designsystem.theme.StepwiseSpacing
import com.stepwise.core.model.Project
import com.stepwise.core.model.ProjectId

@Composable
internal fun AddListItemDialog(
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

@Composable
internal fun TaskListsSaveEffect(
    save: ListSaveState,
    model: TaskListsViewModel,
    stopAdding: () -> Unit,
    onList: (ProjectId) -> Unit,
    scheduled: () -> Unit,
) {
    LaunchedEffect(save) {
        val created = model.createdList
        if (save == ListSaveState.SAVED || save == ListSaveState.SCHEDULED) model.clearSaveStatus()
        if (save == ListSaveState.SAVED) {
            stopAdding()
            created?.let(onList)
        }
        if (save == ListSaveState.SCHEDULED) scheduled()
    }
}

@Composable
internal fun TaskListsBody(
    state: TaskListsState,
    modifier: Modifier,
    content: @Composable (TaskListsState.Content, Modifier) -> Unit,
) {
    when (state) {
        TaskListsState.Loading -> StepwiseLoadingState(modifier = modifier)
        TaskListsState.Unavailable ->
            StepwiseErrorState(message = stringResource(R.string.task_lists_error), modifier = modifier)
        is TaskListsState.Content -> content(state, modifier)
    }
}

@Composable
internal fun ListSectionTitle(title: String) {
    Text(
        title,
        style = MaterialTheme.typography.titleSmall,
        modifier = Modifier.padding(vertical = StepwiseSpacing.small),
    )
}

@Composable
internal fun ListGroup(
    name: String,
    lists: List<Project>,
    content: TaskListsState.Content,
    onList: (ProjectId) -> Unit,
    rename: () -> Unit,
    remove: () -> Unit,
) {
    var expanded by rememberSaveable { mutableStateOf(true) }
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        StepwiseTextButton(
            text =
                stringResource(
                    if (expanded) R.string.task_lists_group_open else R.string.task_lists_group_closed,
                    name,
                ),
            onClick = { expanded = !expanded },
            modifier = Modifier.weight(1f),
        )
        OrganizationMenu(R.string.task_lists_group_options) { close ->
            DropdownMenuItem(text = { Text(stringResource(R.string.task_lists_group_rename)) }, onClick = {
                close()
                rename()
            })
            DropdownMenuItem(text = { Text(stringResource(R.string.task_lists_group_remove)) }, onClick = {
                close()
                remove()
            })
        }
    }
    if (expanded) {
        if (lists.isEmpty()) ListSectionTitle(stringResource(R.string.task_lists_group_empty))
        lists.forEach { list ->
            StepwisePanel { TaskListSummary(content, list, onClick = { onList(list.id) }) }
        }
    }
}

@Composable
internal fun ListOrganizationMenu(
    content: TaskListsState.Content,
    actions: ListOrganizationActions,
) {
    val list = content.selected ?: return
    val layout = content.organization
    val currentGroup = layout.membership[list.id.value]
    val pinLabel = if (list.id.value in layout.pinned) R.string.task_lists_unpin else R.string.task_lists_pin
    OrganizationMenu(R.string.task_lists_options) { close ->
        DropdownMenuItem(text = { Text(stringResource(pinLabel)) }, onClick = {
            close()
            actions.togglePin()
        })
        DropdownMenuItem(text = { Text(stringResource(R.string.task_lists_new_group)) }, onClick = {
            close()
            actions.editGroup(null)
        })
        layout.groups.entries.sortedBy { it.value }.forEach { (id, name) ->
            if (id != currentGroup) {
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.task_lists_move_to_group, name)) },
                    onClick = {
                        close()
                        actions.moveToGroup(id)
                    },
                )
            }
        }
        if (currentGroup != null) {
            DropdownMenuItem(
                text = { Text(stringResource(R.string.task_lists_no_group)) },
                onClick = {
                    close()
                    actions.moveToGroup(null)
                },
            )
        }
    }
}

@Composable
private fun OrganizationMenu(
    label: Int,
    entries: @Composable (() -> Unit) -> Unit,
) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    Box {
        IconButton(onClick = { expanded = true }) {
            Icon(Icons.Filled.MoreVert, contentDescription = stringResource(label))
        }
        DropdownMenu(expanded, onDismissRequest = { expanded = false }) {
            entries { expanded = false }
        }
    }
}

@Composable
internal fun EditListGroup(
    name: String,
    onDismiss: () -> Unit,
    onSave: (String) -> Unit,
) {
    var title by rememberSaveable(name) { mutableStateOf(name) }
    StepwiseDialog(
        title = stringResource(if (name.isBlank()) R.string.task_lists_new_group else R.string.task_lists_group_rename),
        onDismiss = onDismiss,
        confirmLabel = stringResource(R.string.task_form_save),
        onConfirm = { onSave(title) },
        confirmEnabled = title.isNotBlank(),
        dismissLabel = stringResource(R.string.inbox_cancel_action),
        content = { StepwiseTextField(title, { title = it }, stringResource(R.string.task_lists_group_name)) },
    )
}
