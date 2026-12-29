package com.stepwise.app.routine

import com.stepwise.core.common.plusDays
import com.stepwise.core.model.CompositionPlacement
import com.stepwise.core.model.ExecutableKind
import com.stepwise.core.model.RecurrencePattern
import kotlinx.datetime.LocalDate
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

private val WEDNESDAY = LocalDate(2024, 1, 3)
private val FRIDAY = LocalDate(2024, 1, 5)
private val NEXT_MONDAY = LocalDate(2024, 1, 8)
private val FAR_FUTURE = WEDNESDAY.plusDays(30)

/**
 * Regression tests for a confirmed bug (PROJECT_STATE.md, Gap 6): a brand-new routine whose
 * creation day matched none of its own steps' scheduled days was invisible everywhere, with no
 * confirmation it had even saved. These pin the pure date math behind the "Routine saved - next
 * day is X" confirmation, independently of `RoutineEditorViewModel.save()`'s own wiring.
 */
class RoutineNextOccurrenceTest {
    @Test
    fun `finds the next occurrence of a weekly placement that skips today`() {
        val placement = weeklyPlacement(WEDNESDAY, setOf(FRIDAY.dayOfWeek))

        assertEquals(FRIDAY, listOf(placement).nextScheduledDateOnOrAfter(WEDNESDAY))
    }

    @Test
    fun `picks the earliest date across placements with different schedules`() {
        val mondayOnly = weeklyPlacement(WEDNESDAY, setOf(NEXT_MONDAY.dayOfWeek))
        val fridayOnly = weeklyPlacement(WEDNESDAY, setOf(FRIDAY.dayOfWeek))

        val earliest = listOf(mondayOnly, fridayOnly).nextScheduledDateOnOrAfter(WEDNESDAY)

        assertEquals(FRIDAY, earliest)
    }

    @Test
    fun `an on-demand placement with no start date never contributes a date`() {
        val onDemand = weeklyPlacement(startsOn = null)

        assertNull(listOf(onDemand).nextScheduledDateOnOrAfter(WEDNESDAY))
    }

    @Test
    fun `a pattern-less placement with a start date is a one-off on that exact day`() {
        val oneOff = weeklyPlacement(WEDNESDAY, pattern = null)

        assertEquals(WEDNESDAY, listOf(oneOff).nextScheduledDateOnOrAfter(WEDNESDAY))
    }

    @Test
    fun `confirmationFor is null for an edit even when today is skipped`() {
        val placement = weeklyPlacement(WEDNESDAY, setOf(FRIDAY.dayOfWeek))

        val confirmation = confirmationFor(isNewRoutine = false, children = listOf(placement), today = WEDNESDAY)

        assertNull(confirmation.nextDueDate)
    }

    @Test
    fun `confirmationFor is null for a new routine when today is already scheduled`() {
        val placement = weeklyPlacement(WEDNESDAY, setOf(WEDNESDAY.dayOfWeek))

        val confirmation = confirmationFor(isNewRoutine = true, children = listOf(placement), today = WEDNESDAY)

        assertNull(confirmation.nextDueDate)
    }

    @Test
    fun `confirmationFor flags a next due date past the current week as opening next week`() {
        val placement = weeklyPlacement(WEDNESDAY, setOf(NEXT_MONDAY.dayOfWeek))

        val confirmation = confirmationFor(isNewRoutine = true, children = listOf(placement), today = WEDNESDAY)

        assertEquals(NEXT_MONDAY, confirmation.nextDueDate)
        assertTrue(confirmation.opensNextWeek)
        assertTrue(confirmation.canOpenCalendar)
    }

    @Test
    fun `confirmationFor allows the calendar link for a date still within this week`() {
        val placement = weeklyPlacement(WEDNESDAY, setOf(FRIDAY.dayOfWeek))

        val confirmation = confirmationFor(isNewRoutine = true, children = listOf(placement), today = WEDNESDAY)

        assertEquals(FRIDAY, confirmation.nextDueDate)
        assertFalse(confirmation.opensNextWeek)
        assertTrue(confirmation.canOpenCalendar)
    }

    /**
     * Regression test: a brand-new routine's owner can type an arbitrary future start date
     * (RoutineCycleDates.startText), so "next due date" is not always within Plan's this-week/
     * next-week reach. An earlier version of this fix routed "any date other than this week" to
     * ROUTE_NEXT_WEEK unconditionally, which silently opened the wrong week once the due date was
     * two or more weeks out - the dialog must disable the calendar link instead in that case.
     */
    @Test
    fun `confirmationFor disables the calendar link when the due date is beyond next week`() {
        val placement =
            CompositionPlacement(
                id = "step-1",
                sourceType = ExecutableKind.ACTIVITY,
                sourceId = "step-1",
                ruleId = null,
                pattern = null,
                startsOn = FAR_FUTURE,
                endsOn = null,
                time = null,
            )

        val confirmation = confirmationFor(isNewRoutine = true, children = listOf(placement), today = WEDNESDAY)

        assertEquals(FAR_FUTURE, confirmation.nextDueDate)
        assertFalse(confirmation.canOpenCalendar)
    }

    @Test
    fun `finds the next occurrence of an every-n-days placement anchored before the search date`() {
        val placement =
            CompositionPlacement(
                id = "step-1",
                sourceType = ExecutableKind.ACTIVITY,
                sourceId = "step-1",
                ruleId = null,
                pattern = RecurrencePattern.EveryNDays(4),
                startsOn = WEDNESDAY,
                endsOn = null,
                time = null,
            )

        assertEquals(WEDNESDAY.plusDays(4), listOf(placement).nextScheduledDateOnOrAfter(FRIDAY))
    }

    private fun weeklyPlacement(
        startsOn: LocalDate?,
        daysOfWeek: Set<kotlinx.datetime.DayOfWeek>? = null,
        pattern: RecurrencePattern? = daysOfWeek?.let { RecurrencePattern.Weekly(it) },
    ): CompositionPlacement =
        CompositionPlacement(
            id = "step-1",
            sourceType = ExecutableKind.ACTIVITY,
            sourceId = "step-1",
            ruleId = null,
            pattern = pattern,
            startsOn = startsOn,
            endsOn = null,
            time = null,
        )
}
