package com.stepwise.app.routine

import com.stepwise.core.common.plusDays
import com.stepwise.core.common.startOfWeek
import com.stepwise.core.model.CompositionPlacement
import com.stepwise.core.model.occurrenceDatesIn
import kotlinx.datetime.LocalDate

private const val NEXT_OCCURRENCE_SEARCH_WINDOW_DAYS = 400
private const val DAYS_PER_WEEK = 7

/**
 * [canOpenCalendar] is true only while [nextDueDate] falls within Plan's two actually-reachable
 * week tabs (this week or next) - [opensNextWeek] then says which one. A routine whose owner
 * typed a further-out free-text start date still gets [nextDueDate] in the confirmation text,
 * but with no "Open in calendar" action, since neither Plan tab would contain it (a confirmed
 * bug in an earlier version of this fix: the binary this-week/not-this-week flag always routed
 * to "next week" even when the real due date was weeks beyond that).
 */
internal data class RoutineSaveConfirmation(
    val nextDueDate: LocalDate?,
    val opensNextWeek: Boolean,
    val canOpenCalendar: Boolean,
)

/**
 * For a brand-new routine only - an edit always defers to tomorrow and never blanks out today's
 * already-resolved view, so there is nothing to confirm. Null [RoutineSaveConfirmation.nextDueDate]
 * covers both "today already has a step" (nothing new to tell the owner) and "never scheduled at
 * all" (nothing true to tell them).
 */
internal fun confirmationFor(
    isNewRoutine: Boolean,
    children: List<CompositionPlacement>,
    today: LocalDate,
): RoutineSaveConfirmation {
    val nextDueDate = if (isNewRoutine) children.nextScheduledDateOnOrAfter(today)?.takeIf { it != today } else null
    val thisWeek = today.startOfWeek()
    val nextWeek = today.plusDays(DAYS_PER_WEEK).startOfWeek()
    val dueWeek = nextDueDate?.startOfWeek()
    return RoutineSaveConfirmation(
        nextDueDate = nextDueDate,
        opensNextWeek = dueWeek == nextWeek,
        canOpenCalendar = dueWeek == thisWeek || dueWeek == nextWeek,
    )
}

/**
 * The earliest date on or after [date] any of [this]'s placements is actually scheduled, using
 * the same [com.stepwise.core.model.RecurrencePattern.occurrenceDatesIn] resolution
 * `GetCompositionDayUseCase.resolveLocalPlacement` reads a composition day from - so this never
 * disagrees with what Today/Plan will actually show once that date arrives. Returns null when
 * none of the placements is ever scheduled on or after [date] within a bounded search window
 * (e.g. every placement is on-demand only, or already ended).
 */
internal fun List<CompositionPlacement>.nextScheduledDateOnOrAfter(date: LocalDate): LocalDate? {
    val horizon = date.plusDays(NEXT_OCCURRENCE_SEARCH_WINDOW_DAYS)
    return mapNotNull { it.nextOccurrenceOnOrAfter(date, horizon) }.minOrNull()
}

private fun CompositionPlacement.nextOccurrenceOnOrAfter(
    date: LocalDate,
    horizon: LocalDate,
): LocalDate? {
    val starts = startsOn
    val from = starts?.let { maxOf(date, it) }
    if (starts == null || from == null || from > horizon) return null
    val range = from..horizon
    return pattern?.occurrenceDatesIn(starts, endsOn, range)?.firstOrNull() ?: starts.takeIf { it in range }
}
