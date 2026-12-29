package com.stepwise.feature.today

import com.stepwise.core.model.ExecutableKind
import com.stepwise.core.model.TodayItem
import com.stepwise.core.model.TodayItemKind
import com.stepwise.domain.usecase.stableKey
import kotlinx.datetime.LocalDate
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

private val DAY = LocalDate(2026, 12, 29)
private const val ROW_HEIGHT = 100

private fun item(title: String): TodayItem =
    TodayItem(
        kind = TodayItemKind.TASK,
        sourceType = ExecutableKind.TASK,
        sourceId = title,
        title = title,
        date = DAY,
        time = null,
        isCompleted = false,
        goalImpactScore = null,
        recurrenceRuleId = null,
        occurrenceDate = null,
    )

private fun heights(vararg items: TodayItem): (String) -> Int {
    val byKey = items.associate { it.stableKey() to ROW_HEIGHT }
    return { key -> byKey[key] ?: ROW_HEIGHT }
}

class TodayDragReorderTest {
    @Test
    fun `small offset below half the neighbor's height does not swap yet`() {
        val a = item("Alpha")
        val b = item("Beta")
        val order = listOf(a, b)

        val (result, remaining) = reorderByDrag(order, a.stableKey(), ROW_HEIGHT / 4f, heights(a, b))

        assertEquals(listOf("Alpha", "Beta"), result.map { it.title })
        assertEquals(ROW_HEIGHT / 4f, remaining)
    }

    @Test
    fun `crossing half the next row's height swaps down and keeps the leftover offset`() {
        val a = item("Alpha")
        val b = item("Beta")
        val order = listOf(a, b)
        val offset = ROW_HEIGHT * 0.6f

        val (result, remaining) = reorderByDrag(order, a.stableKey(), offset, heights(a, b))

        assertEquals(listOf("Beta", "Alpha"), result.map { it.title })
        assertEquals(offset - ROW_HEIGHT, remaining, 0.001f)
    }

    @Test
    fun `a fast drag crosses two neighbors in one call`() {
        val a = item("Alpha")
        val b = item("Beta")
        val c = item("Gamma")
        val order = listOf(a, b, c)
        val offset = ROW_HEIGHT * 2.6f

        val (result, remaining) = reorderByDrag(order, a.stableKey(), offset, heights(a, b, c))

        assertEquals(listOf("Beta", "Gamma", "Alpha"), result.map { it.title })
        assertEquals(offset - 2 * ROW_HEIGHT, remaining, 0.001f)
    }

    @Test
    fun `dragging up swaps with the previous row instead`() {
        val a = item("Alpha")
        val b = item("Beta")
        val c = item("Gamma")
        val order = listOf(a, b, c)
        val offset = -ROW_HEIGHT * 0.6f

        val (result, remaining) = reorderByDrag(order, c.stableKey(), offset, heights(a, b, c))

        assertEquals(listOf("Alpha", "Gamma", "Beta"), result.map { it.title })
        assertEquals(offset + ROW_HEIGHT, remaining, 0.001f)
    }

    @Test
    fun `dragging past either end of the list simply stops`() {
        val a = item("Alpha")
        val b = item("Beta")
        val order = listOf(a, b)

        val (down, _) = reorderByDrag(order, b.stableKey(), ROW_HEIGHT * 5f, heights(a, b))
        val (up, _) = reorderByDrag(order, a.stableKey(), -ROW_HEIGHT * 5f, heights(a, b))

        assertEquals(listOf("Alpha", "Beta"), down.map { it.title })
        assertEquals(listOf("Alpha", "Beta"), up.map { it.title })
    }

    @Test
    fun `an unknown dragged key leaves the list untouched`() {
        val order = listOf(item("Alpha"), item("Beta"))

        val (result, remaining) =
            reorderByDrag(order, "not-in-the-list", ROW_HEIGHT * 3f, heights(*order.toTypedArray()))

        assertEquals(listOf("Alpha", "Beta"), result.map { it.title })
        assertEquals(ROW_HEIGHT * 3f, remaining)
    }

    @Test
    fun `sameItemSet ignores order, only compares which items are present`() {
        val a = item("Alpha")
        val b = item("Beta")

        assertTrue(sameItemSet(listOf(a, b), listOf(b, a)))
        assertFalse(sameItemSet(listOf(a, b), listOf(a)))
        assertFalse(sameItemSet(listOf(a, b), listOf(a, item("Gamma"))))
    }
}
