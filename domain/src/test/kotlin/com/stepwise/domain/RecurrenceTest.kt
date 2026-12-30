package com.stepwise.domain

import com.stepwise.domain.engine.Recurrence
import com.stepwise.domain.model.Item
import com.stepwise.domain.model.Repeat
import com.stepwise.domain.model.Schedule
import com.stepwise.domain.model.Until
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import org.junit.jupiter.api.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class RecurrenceTest {
    private fun days(
        repeat: Repeat,
        start: LocalDate,
        until: Until = Until.Always,
        count: Int = 4,
    ): List<LocalDate> {
        val item = Item("a", "a", start, schedule = Schedule(date = start, repeat = repeat, until = until))
        return generateSequence(Recurrence.next(item, start)) {
            Recurrence.next(
                item,
                LocalDate.fromEpochDays(
                    it.toEpochDays() + 1,
                ),
            )
        }.take(count)
            .toList()
    }

    @Test
    fun `every three days counts from the first day`() {
        assertEquals(
            listOf(day(12, 30), day(1, 2, 2027), day(1, 5, 2027), day(1, 8, 2027)),
            days(Repeat.EveryDays(3), day(12, 30)),
        )
    }

    @Test
    fun `weekdays skip the days in between`() {
        val repeat = Repeat.Weekdays(setOf(DayOfWeek.MONDAY, DayOfWeek.FRIDAY))
        assertEquals(listOf(day(1, 1, 2027), day(1, 4, 2027)), days(repeat, day(12, 30), count = 2))
    }

    @Test
    fun `the thirty first falls on the last day of a short month`() {
        val repeat = Repeat.Dates(setOf(day(1, 31, 2027)), monthly = true)
        assertEquals(
            listOf(day(1, 31, 2027), day(2, 28, 2027), day(3, 31, 2027)),
            days(repeat, day(1, 31, 2027), count = 3),
        )
    }

    @Test
    fun `picked dates without every month come only once`() {
        val repeat = Repeat.Dates(setOf(day(1, 1, 2027), day(1, 15, 2027)), monthly = false)
        assertEquals(listOf(day(1, 1, 2027), day(1, 15, 2027)), days(repeat, day(12, 30)))
    }

    @Test
    fun `repeat ends on a date or after a number of times`() {
        val daily = Repeat.EveryDays(1)
        assertEquals(2, days(daily, day(12, 30), Until.Date(day(12, 31))).size)
        assertEquals(3, days(daily, day(12, 30), Until.Times(3)).size)
    }

    @Test
    fun `an ended repeat has no next day`() {
        val item =
            Item(
                "a",
                "a",
                day(12, 1),
                schedule = Schedule(day(12, 1), repeat = Repeat.EveryDays(1), until = Until.Date(day(12, 2))),
            )
        assertNull(Recurrence.next(item, day(12, 3)))
    }
}
