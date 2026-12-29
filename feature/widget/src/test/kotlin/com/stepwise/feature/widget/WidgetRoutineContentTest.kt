package com.stepwise.feature.widget

import com.stepwise.core.model.CompositionKind
import com.stepwise.core.model.CompositionPlacement
import com.stepwise.core.model.ExecutableKind
import com.stepwise.core.model.ExecutionStatus
import com.stepwise.core.model.TodayItem
import com.stepwise.core.model.TodayItemKind
import com.stepwise.domain.usecase.CompletionTarget
import com.stepwise.domain.usecase.CompositionDay
import com.stepwise.domain.usecase.CompositionOutcome
import com.stepwise.domain.usecase.RoutineChildOutcome
import com.stepwise.domain.usecase.RoutineDay
import com.stepwise.domain.usecase.ScheduledChild
import kotlinx.datetime.LocalDate
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

/**
 * Plan §3 (`docs/design/TODAY_COPY_WIDGET_PLAN.md`): a routine step must never show twice - once
 * as its own standalone Today item, once inside its routine's card - and a routine card must show
 * exactly its own today's steps, resolved by title.
 */
class WidgetRoutineContentTest {
    private val date = LocalDate(2026, 12, 29)

    private fun target(id: String) = CompletionTarget.OneOff(ExecutableKind.ACTIVITY, id, date)

    private fun child(
        id: String,
        status: ExecutionStatus? = null,
    ): RoutineChildOutcome {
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
        return RoutineChildOutcome(child = scheduled, status = status)
    }

    private fun routineDay(
        compositionId: String,
        title: String,
        children: List<RoutineChildOutcome>,
    ) = RoutineDay(
        day = CompositionDay(compositionId, CompositionKind.ROUTINE, title, date, emptyList(), emptyList()),
        outcome = CompositionOutcome.EMPTY,
        children = children,
    )

    private fun todayItem(
        sourceId: String,
        isCompleted: Boolean = false,
    ) = TodayItem(
        kind = TodayItemKind.ACTIVITY,
        sourceType = ExecutableKind.ACTIVITY,
        sourceId = sourceId,
        title = sourceId,
        date = date,
        time = null,
        isCompleted = isCompleted,
        goalImpactScore = null,
        recurrenceRuleId = null,
        occurrenceDate = null,
    )

    @Test
    fun `a routine-covered item never shows as a standalone Today item`() {
        val row = routineDay("routine-1", "Workout", listOf(child("pushups")))
        val items = listOf(todayItem("pushups"), todayItem("free-standing"))

        val standalone = standaloneTodayItems(items, routineCoveredTargets(listOf(row)))

        assertEquals(listOf("free-standing"), standalone.map { it.sourceId })
    }

    @Test
    fun `an already-completed standalone item is filtered out, routine or not`() {
        val items = listOf(todayItem("done-item", isCompleted = true), todayItem("pending-item"))

        val standalone = standaloneTodayItems(items, routineCoveredTargets(emptyList()))

        assertEquals(listOf("pending-item"), standalone.map { it.sourceId })
    }

    @Test
    fun `a rest day with no scheduled steps produces no routine row`() {
        val restDay = routineDay("routine-1", "Rest", emptyList())

        val rows = todayRoutineRows(listOf(restDay), emptyMap())

        assertEquals(emptyList<WidgetRoutineRow>(), rows)
    }

    @Test
    fun `a scheduled routine resolves its own title, step titles and done count`() {
        val row = routineDay("routine-1", "Workout", listOf(child("pushups", ExecutionStatus.DONE), child("squats")))
        val titles: Map<CompletionTarget, String> =
            mapOf(target("pushups") to "Push-ups", target("squats") to "Squats")

        val rows = todayRoutineRows(listOf(row), titles)

        val steps = listOf("Push-ups", "Squats")
        val expected = WidgetRoutineRow("routine-1", "Workout", doneCount = 1, totalCount = 2, steps)
        assertEquals(listOf(expected), rows)
    }
}
