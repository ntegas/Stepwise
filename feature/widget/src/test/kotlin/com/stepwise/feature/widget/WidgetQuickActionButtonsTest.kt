package com.stepwise.feature.widget

import com.stepwise.core.model.ExecutableKind
import com.stepwise.core.model.TodayItem
import com.stepwise.core.model.TodayItemKind
import com.stepwise.core.model.WidgetDetailLevel
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime
import kotlin.test.Test
import kotlin.test.assertEquals

// DEV-030 review fix (logic reviewer, LOW): the widget's privacy-masking logic had zero test
// coverage. Pure Kotlin mapping, no Android/Glance framework API touched - plain JUnit5, same
// reasoning WidgetActionsTest's own header comment already gives for this module's other
// pure-mapping tests.
class WidgetQuickActionButtonsTest {
    private val item =
        TodayItem(
            kind = TodayItemKind.TASK,
            sourceType = ExecutableKind.TASK,
            sourceId = "task-1",
            title = "Pay rent",
            date = LocalDate(2026, 12, 3),
            time = LocalTime(9, 30),
            isCompleted = false,
            goalImpactScore = null,
            recurrenceRuleId = null,
            occurrenceDate = null,
        )

    @Test
    fun `FULL detail shows the real title alongside its time`() {
        val result = item.titleWithTime(WidgetDetailLevel.FULL, hiddenLabel = "Hidden")

        assertEquals("09:30 — Pay rent", result)
    }

    @Test
    fun `HIDE_SENSITIVE_VALUES masks only the title, never the scheduled time`() {
        val result = item.titleWithTime(WidgetDetailLevel.HIDE_SENSITIVE_VALUES, hiddenLabel = "Hidden")

        assertEquals("09:30 — Hidden", result)
    }

    @Test
    fun `an item with no time renders just the (possibly masked) title`() {
        val untimed = item.copy(time = null)

        assertEquals("Pay rent", untimed.titleWithTime(WidgetDetailLevel.FULL, hiddenLabel = "Hidden"))
        assertEquals("Hidden", untimed.titleWithTime(WidgetDetailLevel.HIDE_SENSITIVE_VALUES, hiddenLabel = "Hidden"))
    }
}
