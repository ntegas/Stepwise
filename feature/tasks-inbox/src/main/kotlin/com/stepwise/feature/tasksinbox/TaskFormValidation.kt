package com.stepwise.feature.tasksinbox

import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime

/**
 * Pure Create/Edit Task form validation - the same extraction [GoalFormValidation.kt]'s own
 * KDoc states a reason for (keeps [TaskFormViewModel]'s own `save()` from growing a second
 * responsibility).
 *
 * [time] was added at DEV-027 (Notifications) specifically because a Reminder needs a concrete
 * anchor time to fire relative to (`ADR-019`) and this form previously exposed no way to set
 * [com.stepwise.core.model.Task.time] at all - plain ISO text, the same minimal convention
 * [date] already uses, not a new picker component.
 */
internal data class ValidatedTaskFormInput(
    val title: String,
    val date: LocalDate?,
    val time: LocalTime?,
    val priority: Int?,
)

internal data class TaskFormValidationResult(
    val validated: ValidatedTaskFormInput?,
    val titleError: Boolean,
    val dateError: Boolean,
    val timeError: Boolean,
    val priorityError: Boolean,
)

internal fun validateTaskForm(current: TaskFormUiState): TaskFormValidationResult {
    val title = current.title.trim()
    val titleInvalid = title.isBlank()
    val dateText = current.date.trim()
    val date = if (dateText.isBlank()) null else parseDate(dateText)
    val dateInvalid = dateText.isNotBlank() && date == null
    val timeText = current.time.trim()
    val time = if (timeText.isBlank()) null else parseTime(timeText)
    val timeInvalid = timeText.isNotBlank() && time == null
    val priorityText = current.priority.trim()
    val priority = priorityText.toIntOrNull()
    val priorityInvalid = priorityText.isNotBlank() && priority == null
    val anyInvalid = titleInvalid || dateInvalid || timeInvalid || priorityInvalid
    return TaskFormValidationResult(
        validated = if (anyInvalid) null else ValidatedTaskFormInput(title, date, time, priority),
        titleError = titleInvalid,
        dateError = dateInvalid,
        timeError = timeInvalid,
        priorityError = priorityInvalid,
    )
}

private fun parseDate(dateText: String): LocalDate? = runCatching { LocalDate.parse(dateText) }.getOrNull()

private fun parseTime(timeText: String): LocalTime? = runCatching { LocalTime.parse(timeText) }.getOrNull()
