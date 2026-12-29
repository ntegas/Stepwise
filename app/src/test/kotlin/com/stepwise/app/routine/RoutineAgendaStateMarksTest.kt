package com.stepwise.app.routine

import com.stepwise.core.model.CompositionKind
import com.stepwise.core.model.CompositionPlacement
import com.stepwise.core.model.ExecutableKind
import com.stepwise.domain.usecase.CompletionTarget
import com.stepwise.domain.usecase.CompositionDay
import com.stepwise.domain.usecase.CompositionOutcome
import com.stepwise.domain.usecase.RoutineChildOutcome
import com.stepwise.domain.usecase.RoutineDay
import com.stepwise.domain.usecase.ScheduledChild
import kotlinx.datetime.LocalDate
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

// FB-W? ERR-006: the calendar grid must tell a day with no scheduled routine occurrence (a rest
// day) apart from a day that had one and it was missed - these are two different
// CompositionOutcome values (EMPTY vs MISSED) and must stay two different test scenarios rather
// than one "no mark" case, per the owner's explicit instruction.
class RoutineAgendaStateMarksTest {
    private val routineId = "routine-1"
    private val date = LocalDate(2026, 12, 1)

    private fun routineDay(
        outcome: CompositionOutcome,
        scheduled: Boolean,
    ): RoutineDay {
        val scheduledChildren =
            if (scheduled) {
                listOf(
                    ScheduledChild(
                        placement =
                            CompositionPlacement(
                                id = "placement-1",
                                sourceType = ExecutableKind.ACTIVITY,
                                sourceId = "activity-1",
                                ruleId = null,
                                pattern = null,
                                startsOn = null,
                                endsOn = null,
                                time = null,
                            ),
                        target = CompletionTarget.OneOff(ExecutableKind.ACTIVITY, "activity-1", date),
                        skipped = false,
                        linkedSessionId = null,
                    ),
                )
            } else {
                emptyList()
            }
        val children = scheduledChildren.map { RoutineChildOutcome(child = it, status = null) }
        return RoutineDay(
            day =
                CompositionDay(
                    routineId,
                    CompositionKind.ROUTINE,
                    "Morning Routine",
                    date,
                    scheduledChildren,
                    emptyList(),
                ),
            outcome = outcome,
            children = children,
        )
    }

    private fun state(days: Map<LocalDate, List<RoutineDay>>) = RoutineAgendaState(days = days)

    @Test
    fun `rest day - no scheduled occurrence - gets no mark at all`() {
        val restDay = routineDay(outcome = CompositionOutcome.EMPTY, scheduled = false)
        val marks = state(mapOf(date to listOf(restDay))).marks()
        assertTrue(marks.isEmpty())
        assertNull(marks[date])
    }

    @Test
    fun `missed workout - scheduled but not done - gets a distinct MISSED mark`() {
        val missed = routineDay(outcome = CompositionOutcome.MISSED, scheduled = true)
        val marks = state(mapOf(date to listOf(missed))).marks()
        val mark = marks.getValue(date)
        assertEquals(1, mark.count)
        assertEquals(CompositionOutcome.MISSED, mark.outcome)
    }

    @Test
    fun `mixed outcomes on the same date collapse to a null outcome, not an invented Partial`() {
        val done = routineDay(outcome = CompositionOutcome.DONE, scheduled = true)
        val missed = routineDay(outcome = CompositionOutcome.MISSED, scheduled = true)
        val marks = state(mapOf(date to listOf(done, missed))).marks()
        val mark = marks.getValue(date)
        assertEquals(2, mark.count)
        assertNull(mark.outcome)
    }
}
