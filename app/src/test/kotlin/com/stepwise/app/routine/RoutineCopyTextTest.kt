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
import org.junit.jupiter.api.Test

// Plan §2 (TODAY_COPY_WIDGET_PLAN.md): "Проверять дату по открытой карточке" - the two tests
// below pin that a day with no scheduled steps copies the title alone (never another day's
// steps), and that a scheduled day copies exactly its own children, in order.
class RoutineCopyTextTest {
    private val date = LocalDate(2026, 12, 29)

    private fun target(id: String) = CompletionTarget.OneOff(ExecutableKind.ACTIVITY, id, date)

    private fun child(id: String): RoutineChildOutcome {
        val placement =
            CompositionPlacement(
                id = "placement-$id",
                sourceType = ExecutableKind.ACTIVITY,
                sourceId = id,
                ruleId = null,
                pattern = null,
                startsOn = null,
                endsOn = null,
                time = null,
            )
        val scheduled = ScheduledChild(placement, target(id), skipped = false, linkedSessionId = null)
        return RoutineChildOutcome(child = scheduled, status = null)
    }

    private fun routineDay(
        title: String,
        children: List<RoutineChildOutcome>,
    ) = RoutineDay(
        day = CompositionDay("routine-1", CompositionKind.ROUTINE, title, date, emptyList(), emptyList()),
        outcome = CompositionOutcome.EMPTY,
        children = children,
    )

    @Test
    fun `a rest day with no scheduled steps copies just the title`() {
        val text = routineCopyText(routineDay("Morning Routine", emptyList()), emptyMap())
        assertEquals("Morning Routine", text)
    }

    @Test
    fun `a scheduled day copies its own title then its own steps, in execution order`() {
        val row = routineDay("Workout", listOf(child("pushups"), child("squats")))
        val titles: Map<CompletionTarget, String> =
            mapOf(target("pushups") to "Push-ups", target("squats") to "Squats")

        val text = routineCopyText(row, titles)

        assertEquals("Workout\nPush-ups\nSquats", text)
    }

    @Test
    fun `a step with no resolved title is skipped, not left as a blank line`() {
        val row = routineDay("Workout", listOf(child("pushups"), child("unknown")))
        val titles: Map<CompletionTarget, String> = mapOf(target("pushups") to "Push-ups")

        val text = routineCopyText(row, titles)

        assertEquals("Workout\nPush-ups", text)
    }

    @Test
    fun `a Wednesday card never copies Monday's or today's steps`() {
        val monday = LocalDate(2026, 12, 28)
        val mondayTarget = CompletionTarget.OneOff(ExecutableKind.ACTIVITY, "monday-step", monday)
        val wednesdayRow = routineDay("Workout", listOf(child("pushups")))
        // The titles map can carry other dates' resolutions too (it's keyed by target, which
        // already encodes its own date) - routineCopyText must still only emit this row's own
        // children, not iterate the whole titles map.
        val titles: Map<CompletionTarget, String> =
            mapOf(target("pushups") to "Push-ups", mondayTarget to "Monday-only step")

        val text = routineCopyText(wednesdayRow, titles)

        assertEquals("Workout\nPush-ups", text)
    }
}
