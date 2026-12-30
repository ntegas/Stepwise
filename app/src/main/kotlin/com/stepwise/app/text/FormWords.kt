package com.stepwise.app.text

import com.stepwise.app.R
import com.stepwise.domain.model.Goal
import com.stepwise.domain.model.Item
import com.stepwise.domain.model.Metric
import com.stepwise.domain.model.Remind
import com.stepwise.domain.model.Repeat
import com.stepwise.domain.model.TimeSlot
import com.stepwise.domain.model.TimerSpec
import kotlinx.datetime.LocalDate
import kotlinx.datetime.daysUntil

/** Settings of a deed in a few words: on the right of a form row and as facts on the page of the deed. */
class FormWords(
    private val words: Words,
    private val today: LocalDate,
) {
    fun whenValue(item: Item): String {
        val date = item.schedule.date
        val due = item.schedule.due
        return when {
            due != null -> words.get(R.string.when_until, words.date(due, today))
            date == null -> words.get(R.string.none)
            item.schedule.repeat != null -> words.get(R.string.when_from, words.date(date, today))
            else -> words.near(date, today)
        }
    }

    fun repeatValue(item: Item): String = words.repeat(item).ifEmpty { words.get(R.string.none) }

    fun timerValue(timer: TimerSpec?): String =
        when (timer) {
            null -> words.get(R.string.none)
            is TimerSpec.Down -> words.get(R.string.timer_down_value, words.duration(timer.seconds.toLong()))
            TimerSpec.Up -> words.get(R.string.timer_up_value)
        }

    fun remindValue(remind: Remind?): String =
        when (remind) {
            null -> words.get(R.string.none)
            is Remind.At -> words.get(R.string.remind_at_value, words.time(remind.time))
            is Remind.Before ->
                when (remind.minutes) {
                    0 -> words.get(R.string.remind_start_value)
                    HALF_HOUR -> words.get(R.string.remind_30_value)
                    else -> words.get(R.string.remind_60_value)
                }
        }

    /** What a goal counts and what one mark gives it. The name of the deed is never looked at. */
    fun goalNote(goal: Goal): String =
        when (goal.metric) {
            Metric.TIME -> words.get(R.string.goal_by_time)
            Metric.TIMES -> words.get(R.string.goal_by_times)
            Metric.AMOUNT ->
                if (goal.unit.isBlank()) {
                    words.get(
                        R.string.goal_by_amount_plain,
                    )
                } else {
                    words.get(R.string.goal_by_amount, goal.unit)
                }
            Metric.MONEY -> words.get(R.string.goal_by_money)
            Metric.STAGES -> words.get(R.string.goal_by_stages)
            Metric.NONE -> words.get(R.string.goal_by_none)
        }

    fun datesNote(repeat: Repeat.Dates): String {
        val sorted = repeat.dates.sorted()
        if (sorted.isEmpty()) return words.get(R.string.dates_none)
        if (!repeat.monthly) return words.get(R.string.dates_only, joined(sorted.map { words.date(it, today) }))
        val days = sorted.map { it.day }.distinct().sorted()
        val note = words.get(R.string.dates_monthly, joined(days.map { it.toString() }))
        return if (days.last() > SHORTEST_MONTH) "$note ${words.get(R.string.dates_short_month)}" else note
    }

    private fun joined(parts: List<String>): String =
        if (parts.size ==
            1
        ) {
            parts.single()
        } else {
            words.get(R.string.and, parts.dropLast(1).joinToString(", "), parts.last())
        }

    // Facts

    fun due(due: LocalDate): String {
        val left = today.daysUntil(due)
        val date = words.date(due, today)
        return if (left >
            0
        ) {
            words.get(R.string.fact_due_left, date, words.count(R.plurals.left_days, left))
        } else {
            words.get(R.string.fact_due, date)
        }
    }

    fun showBefore(before: Int?): String = words.array(R.array.fact_show)[SHOW_BEFORE.indexOf(before).coerceAtLeast(0)]

    fun slot(slot: TimeSlot): String {
        val time = words.slot(slot)
        return when {
            slot.end == null -> time
            slot.autoMark -> words.get(R.string.fact_auto, time)
            slot.ask -> words.get(R.string.fact_ask, time)
            else -> time
        }
    }

    fun remind(remind: Remind): String =
        when (remind) {
            is Remind.At -> words.get(R.string.fact_remind_at, words.time(remind.time))
            is Remind.Before ->
                words.get(
                    when (remind.minutes) {
                        0 -> R.string.fact_remind_start
                        HALF_HOUR -> R.string.fact_remind_30
                        else -> R.string.fact_remind_60
                    },
                )
        }

    /** Under a step: when it comes and how long it takes. */
    fun step(item: Item): String {
        val time = (item.timer as? TimerSpec.Down)?.let { words.duration(it.seconds.toLong()) }
        val slot = item.schedule.time?.let(words::slot)
        return listOfNotNull(
            words.repeat(item).ifEmpty { words.get(R.string.each_time) },
            slot,
            time,
        ).joinToString(" · ")
    }

    /** Under an exercise: its own repeat and time, or nothing. */
    fun exercise(item: Item): String {
        val time = (item.timer as? TimerSpec.Down)?.let { words.duration(it.seconds.toLong()) }
        return listOfNotNull(
            words.repeat(item).ifEmpty {
                null
            },
            time,
        ).joinToString(" · ").ifEmpty { item.note.lineSequence().first() }
    }

    companion object {
        const val HALF_HOUR = 30
        const val HOUR = 60
        private const val SHORTEST_MONTH = 28

        /** The choices of "Показать в «Сегодня»": at once, a week, 3 days, a day, on the day. */
        val SHOW_BEFORE: List<Int?> = listOf(null, 7, 3, 1, 0)
    }
}
