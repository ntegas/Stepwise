package com.stepwise.domain.usecase

import com.stepwise.core.common.plusDays
import com.stepwise.core.model.RecurrencePattern
import com.stepwise.core.model.RecurrenceRule
import com.stepwise.core.model.Task
import com.stepwise.core.model.occurrenceDatesIn
import com.stepwise.core.model.weekdaysOn
import kotlinx.datetime.LocalDate

internal fun RecurrenceRule.isEditableChecklistDay(date: LocalDate): Boolean =
    pattern is RecurrencePattern.Weekly && date in occurrenceDatesIn(date..date)

/** Project a day's checkboxes for display only. Persist the original template and its dated marks. */
fun Task.forChecklistDay(date: LocalDate): Task {
    if (steps.isEmpty()) return this
    val checks = stepChecksByDate[date].orEmpty()
    val scheduled = steps.filter { step -> step.weekdaysOn(date)?.contains(date.dayOfWeek) != false }
    return copy(
        steps = scheduled.map { it.copy(checked = it.id in checks) },
        checklistCompletedOn = date.takeIf { scheduled.isNotEmpty() && scheduled.all { step -> step.id in checks } },
    )
}

/** The first date whose checklist membership can change without altering a marked day. */
fun Task.nextChecklistScheduleChange(today: LocalDate): LocalDate =
    maxOf(today, stepChecksByDate.keys.maxOrNull() ?: today).plusDays(1)
