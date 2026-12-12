package com.stepwise.domain.usecase

import com.stepwise.core.model.RecurrencePattern
import com.stepwise.core.model.RecurrenceRule
import com.stepwise.core.model.Task
import com.stepwise.core.model.occurrenceDatesIn
import kotlinx.datetime.LocalDate

internal fun RecurrenceRule.isEditableChecklistDay(date: LocalDate): Boolean =
    pattern is RecurrencePattern.Weekly && date in occurrenceDatesIn(date..date)

/** Project a day's checkboxes for display only. Persist the original template and its dated marks. */
fun Task.forChecklistDay(date: LocalDate): Task {
    if (steps.isEmpty()) return this
    val checks = stepChecksByDate[date].orEmpty()
    return copy(
        steps = steps.map { it.copy(checked = it.id in checks) },
        checklistCompletedOn = date.takeIf { steps.all { step -> step.id in checks } },
    )
}
