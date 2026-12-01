package com.stepwise.feature.tasksinbox

import kotlinx.datetime.LocalDate

/**
 * Pure Create/Edit Task form validation - the same extraction [GoalFormValidation.kt]'s own
 * KDoc states a reason for (keeps [TaskFormViewModel]'s own `save()` from growing a second
 * responsibility).
 */
internal data class ValidatedTaskFormInput(
    val title: String,
    val date: LocalDate?,
    val priority: Int?,
)

internal data class TaskFormValidationResult(
    val validated: ValidatedTaskFormInput?,
    val titleError: Boolean,
    val dateError: Boolean,
    val priorityError: Boolean,
)

internal fun validateTaskForm(current: TaskFormUiState): TaskFormValidationResult {
    val title = current.title.trim()
    val titleInvalid = title.isBlank()
    val dateText = current.date.trim()
    val date = if (dateText.isBlank()) null else parseDate(dateText)
    val dateInvalid = dateText.isNotBlank() && date == null
    val priorityText = current.priority.trim()
    val priority = priorityText.toIntOrNull()
    val priorityInvalid = priorityText.isNotBlank() && priority == null
    val anyInvalid = titleInvalid || dateInvalid || priorityInvalid
    return TaskFormValidationResult(
        validated = if (anyInvalid) null else ValidatedTaskFormInput(title, date, priority),
        titleError = titleInvalid,
        dateError = dateInvalid,
        priorityError = priorityInvalid,
    )
}

private fun parseDate(dateText: String): LocalDate? = runCatching { LocalDate.parse(dateText) }.getOrNull()
