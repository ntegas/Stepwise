package com.stepwise.core.model

import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate

/** A change to checklist membership, effective from a local date. */
data class StepWeekdays(
    val from: LocalDate,
    val days: Set<DayOfWeek>,
)

fun TaskStep.weekdaysOn(date: LocalDate): Set<DayOfWeek>? =
    weekdayRevisions.filter { it.from <= date }.maxByOrNull { it.from }?.days
