package com.stepwise.feature.widget

import androidx.glance.action.ActionParameters
import com.stepwise.core.model.ExecutableKind
import com.stepwise.core.model.RecurrenceRuleId
import com.stepwise.core.model.TodayItem
import com.stepwise.core.model.TodayItemKind
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

// Pure Kotlin mapping, no Room/Android framework API touched - plain JUnit5, no Robolectric
// runner needed, same reasoning OutboxDrainerTest's own conflictCopyToPayload test already gives
// for a comparable pure-mapping function in a different module.
class WidgetActionsTest {
    private val keySourceType = ActionParameters.Key<String>("sourceType")
    private val keySourceId = ActionParameters.Key<String>("sourceId")
    private val keyDate = ActionParameters.Key<String>("date")
    private val keyRecurrenceRuleId = ActionParameters.Key<String>("recurrenceRuleId")

    @Test
    fun `a one-off item's parameters carry its own date, with no recurrenceRuleId key at all`() {
        val item = oneOffTask(date = LocalDate(2026, 12, 3))

        val parameters = item.toActionParameters()

        assertEquals("TASK", parameters[keySourceType])
        assertEquals("task-1", parameters[keySourceId])
        assertEquals("2026-12-03", parameters[keyDate])
        assertNull(parameters[keyRecurrenceRuleId])
    }

    @Test
    fun `a recurring item's parameters carry its recurrenceRuleId and occurrenceDate, not the display date`() {
        val item =
            recurringActivity(
                displayDate = LocalDate(2026, 12, 3),
                occurrenceDate = LocalDate(2026, 11, 30),
                ruleId = RecurrenceRuleId("rule-1"),
            )

        val parameters = item.toActionParameters()

        assertEquals("ACTIVITY", parameters[keySourceType])
        assertEquals("2026-11-30", parameters[keyDate])
        assertEquals("rule-1", parameters[keyRecurrenceRuleId])
    }

    @Test
    fun `a recurring item with no distinct occurrenceDate falls back to its display date`() {
        val item =
            recurringActivity(
                displayDate = LocalDate(2026, 12, 3),
                occurrenceDate = null,
                ruleId = RecurrenceRuleId("rule-1"),
            )

        val parameters = item.toActionParameters()

        assertEquals("2026-12-03", parameters[keyDate])
    }

    private fun oneOffTask(date: LocalDate) =
        TodayItem(
            kind = TodayItemKind.TASK,
            sourceType = ExecutableKind.TASK,
            sourceId = "task-1",
            title = "Buy groceries",
            date = date,
            time = null,
            isCompleted = false,
            goalImpactScore = null,
            recurrenceRuleId = null,
            occurrenceDate = null,
        )

    private fun recurringActivity(
        displayDate: LocalDate,
        occurrenceDate: LocalDate?,
        ruleId: RecurrenceRuleId,
    ) = TodayItem(
        kind = TodayItemKind.ACTIVITY,
        sourceType = ExecutableKind.ACTIVITY,
        sourceId = "activity-1",
        title = "Morning run",
        date = displayDate,
        time = null,
        isCompleted = false,
        goalImpactScore = null,
        recurrenceRuleId = ruleId,
        occurrenceDate = occurrenceDate,
    )
}
