package com.stepwise.feature.tasksinbox

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.stepwise.core.designsystem.component.StepwiseTextButton
import com.stepwise.core.designsystem.component.StepwiseTextField
import com.stepwise.core.designsystem.theme.StepwiseSpacing
import com.stepwise.core.model.TaskStep

@Composable
internal fun TaskStepsEditor(
    steps: List<TaskStep>,
    showErrors: Boolean,
    onAdd: () -> Unit,
    onRename: (String, String) -> Unit,
    onRemove: (String) -> Unit,
) {
    steps.forEachIndexed { index, step ->
        key(step.id) {
            Row(
                modifier = Modifier.padding(top = StepwiseSpacing.small),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val isError = showErrors && step.title.isBlank()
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
    StepwiseTextButton(
        text = stringResource(R.string.task_form_add_step),
        onClick = onAdd,
    )
}
