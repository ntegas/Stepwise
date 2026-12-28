package com.stepwise.feature.tasksinbox

import androidx.compose.runtime.Composable

class ActionEditorExtensions(
    val options: @Composable () -> Unit = {},
    val fields: (@Composable (String) -> Unit)? = null,
)

internal fun TaskFormUiState.canChooseTracking(): Boolean =
    mode is TaskFormMode.Create &&
        !isSubmitting &&
        !saved &&
        !hasActionOptions &&
        steps.isEmpty() &&
        date.isBlank() &&
        time.isBlank() &&
        repeatDays.isEmpty()
