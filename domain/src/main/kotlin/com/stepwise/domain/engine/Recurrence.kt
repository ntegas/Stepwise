package com.stepwise.domain.engine

import com.stepwise.domain.model.Item
import com.stepwise.domain.model.Repeat
import com.stepwise.domain.model.Until
import kotlinx.datetime.LocalDate
import kotlinx.datetime.daysUntil

/** Repeats tied to the calendar. The circle depends on what was done, so it lives in [Circle]. */
object Recurrence {
    private const val HORIZON_DAYS = 366 * 5

    /** The first day a repeating item can come. */
    fun startOf(item: Item): LocalDate = item.schedule.date ?: item.schedule.due ?: item.createdOn

    fun occursOn(
        item: Item,
        day: LocalDate,
    ): Boolean {
        val repeat = item.schedule.repeat ?: return false
        val start = startOf(item)
        return day >= start && matches(repeat, start, day) && allowed(item, repeat, start, day)
    }

    fun next(
        item: Item,
        from: LocalDate,
    ): LocalDate? {
        val first = maxOf(from, startOf(item))
        return daysFrom(first, first.plusDays(HORIZON_DAYS)).firstOrNull { occursOn(item, it) }
    }

    fun previous(
        item: Item,
        from: LocalDate,
    ): LocalDate? {
        val start = startOf(item)
        if (from < start) return null
        return (0..start.daysUntil(from)).asSequence().map { from.plusDays(-it) }.firstOrNull { occursOn(item, it) }
    }

    private fun matches(
        repeat: Repeat,
        start: LocalDate,
        day: LocalDate,
    ): Boolean =
        when (repeat) {
            is Repeat.EveryDays -> start.daysUntil(day) % repeat.days.coerceAtLeast(1) == 0
            is Repeat.Weekdays -> day.dayOfWeek in repeat.days
            is Repeat.Dates ->
                if (repeat.monthly) repeat.dates.any { onSameNumber(it, day) } else day in repeat.dates
            is Repeat.Circle -> false
        }

    /** A missing 29, 30 or 31 falls on the last day of a short month. */
    private fun onSameNumber(
        picked: LocalDate,
        day: LocalDate,
    ): Boolean = minOf(picked.day, day.lengthOfMonth()) == day.day

    private fun allowed(
        item: Item,
        repeat: Repeat,
        start: LocalDate,
        day: LocalDate,
    ): Boolean =
        when (val until = item.schedule.until) {
            Until.Always -> true
            is Until.Date -> day <= until.last
            is Until.Times -> daysFrom(start, day).count { matches(repeat, start, it) } <= until.count
        }
}
