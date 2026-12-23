package com.stepwise.feature.tasksinbox

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.stepwise.core.designsystem.component.StepwiseTextButton
import com.stepwise.core.designsystem.component.StepwiseTextField
import com.stepwise.core.designsystem.theme.StepwiseSpacing

@Composable
internal fun TaskStepsEditor(
    state: TaskFormUiState,
    onAdd: () -> Unit,
    onRename: (String, String) -> Unit,
    onRemove: (String) -> Unit,
    onCheck: (String, Boolean) -> Unit,
) {
    state.checklistDay?.let { Text(it) }
    state.steps.forEachIndexed { index, step ->
        key(step.id) {
            Row(
                modifier = Modifier.padding(top = StepwiseSpacing.small),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (state.mode is TaskFormMode.Edit) {
                    val checkLabel = stringResource(R.string.task_form_check_step, step.title)
                    Checkbox(
                        checked = step.checked,
                        onCheckedChange = { onCheck(step.id, it) },
                        // `stepsLocked` keeps the step list itself (rename/remove) frozen once
                        // executed, but unchecking a box is the correction path - the domain
                        // layer tombstones the recorded Session and reopens the checklist rather
                        // than this screen refusing the tap outright.
                        enabled = state.canCheckSteps && !state.isSubmitting,
                        modifier = Modifier.semantics { contentDescription = checkLabel },
                    )
                }
                if (state.stepsLocked || state.hasRepeatRule) {
                    Text(step.title)
                } else {
                    val isError = state.showStepErrors && step.title.isBlank()
                    StepwiseTextField(
                        value = step.title,
                        onValueChange = { onRename(step.id, it) },
                        label = stringResource(R.string.task_form_step, index + 1),
                        modifier = Modifier.weight(1f),
                        isError = isError,
                        supportingText = if (isError) stringResource(R.string.task_form_step_required) else null,
                    )
                    IconButton(onClick = { onRemove(step.id) }) {
                        Icon(
                            imageVector = Icons.Filled.Delete,
                            contentDescription = stringResource(R.string.task_form_remove_step, index + 1),
                        )
                    }
                }
            }
        }
    }
    if (state.stepsLocked) {
        Text(stringResource(R.string.task_form_checklist_done))
    } else {
        if (state.steps.any { it.checked }) Text(stringResource(R.string.task_form_checklist_partial))
        if (!state.hasRepeatRule) {
            StepwiseTextButton(
                text = stringResource(R.string.task_form_add_step),
                onClick = onAdd,
            )
        }
    }
}
