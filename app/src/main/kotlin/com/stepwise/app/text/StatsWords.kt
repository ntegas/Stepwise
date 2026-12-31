package com.stepwise.app.text

import com.stepwise.app.R
import com.stepwise.domain.engine.Bar
import com.stepwise.domain.engine.Period
import com.stepwise.domain.engine.Proud
import com.stepwise.domain.engine.Stats
import com.stepwise.domain.engine.Way
import com.stepwise.domain.model.Area
import kotlinx.datetime.LocalDate
import kotlinx.datetime.number

/** The phrases of "Статистика": what grew and what was done, never what was missed. */
class StatsWords(
    private val words: Words,
    private val way: WayWords,
    private val today: LocalDate,
) {
    fun sub(stats: Stats): String {
        val since = stats.since
        return when (stats.period) {
            Period.WEEK -> words.get(R.string.stats_done_week)
            Period.MONTH -> words.get(R.string.stats_done_month)
            Period.YEAR ->
                if (since != null && since > stats.from) {
                    words.get(R.string.stats_done_since, words.array(R.array.month_since)[since.month.number - 1])
                } else {
                    words.get(R.string.stats_done_year)
                }
        }
    }

    /** Seconds are told only while there is less than a minute. */
    private fun whole(seconds: Long): Long = if (seconds < MINUTE) seconds else seconds / MINUTE * MINUTE

    fun fact(stats: Stats): String {
        val more = stats.done - stats.before
        val grown = more > 0 && stats.before > 0
        return when {
            stats.period == Period.YEAR -> year(stats)
            stats.period == Period.MONTH && grown -> words.get(R.string.stats_more_month, more)
            stats.seconds > 0 -> words.get(R.string.stats_time, words.duration(whole(stats.seconds)))
            grown -> words.get(R.string.stats_more_week, more)
            else -> ""
        }
    }

    /** "В декабре в 3 раза больше, чем в апреле: 132 против 42." */
    private fun year(stats: Stats): String {
        val first = stats.bars.firstOrNull { it.done > 0 } ?: return ""
        val last = stats.bars.last()
        if (last.done <= first.done || last == first) return ""
        val inMonths = words.array(R.array.month_in)
        val now = words.capital(inMonths[last.from.month.number - 1])
        val then = inMonths[first.from.month.number - 1]
        val ratio = Way.ratio(first.done.toDouble(), last.done.toDouble())
        return if (ratio == null) {
            words.get(R.string.stats_year_more, now, last.done - first.done, then)
        } else {
            words.get(R.string.stats_year_times, now, way.times(ratio), then, last.done, first.done)
        }
    }

    fun proud(
        proud: Proud,
        period: Period,
    ): Pair<String, String> =
        when (proud) {
            is Proud.Reached ->
                words.count(R.plurals.goals_reached, proud.count) to
                    words.get(
                        if (proud.count ==
                            1
                        ) {
                            R.string.reached_on
                        } else {
                            R.string.reached_last
                        },
                        words.date(proud.last, today),
                    )
            is Proud.About -> (proud.goal?.title ?: proud.item?.title).orEmpty() to about(proud, period)
        }

    private fun about(
        proud: Proud.About,
        period: Period,
    ): String {
        val long = { value: Double -> words.long(proud.measure, value) }
        return when (proud) {
            is Proud.Passed -> words.get(R.string.proud_passed, long(proud.value), words.date(proud.day, today))
            is Proud.BestMonth -> words.get(R.string.proud_best, long(proud.value))
            is Proud.Near ->
                words.get(
                    R.string.proud_near,
                    long(proud.value),
                    long(proud.next),
                    words.exact(
                        proud.measure,
                        proud.next - proud.value,
                    ),
                )
            is Proud.Grew -> {
                val id =
                    when (period) {
                        Period.WEEK -> R.string.proud_grew_week
                        Period.MONTH -> R.string.proud_grew_month
                        Period.YEAR -> R.string.proud_grew_year
                    }
                val all = words.exact(proud.measure, proud.value)
                if (proud.added >=
                    proud.value
                ) {
                    words.get(R.string.cheer_already, all)
                } else {
                    words.get(id, all, words.exact(proud.measure, proud.added))
                }
            }
        }
    }

    fun bar(
        bar: Bar,
        period: Period,
    ): String =
        when (period) {
            Period.WEEK -> words.weekdayShort(bar.from.dayOfWeek)
            Period.MONTH -> {
                val from =
                    if (bar.from.month ==
                        bar.to.month
                    ) {
                        "${bar.from.day}"
                    } else {
                        "${bar.from.day} ${words.monthShort(bar.from)}"
                    }
                "$from–${bar.to.day} ${words.monthShort(bar.to)}"
            }
            Period.YEAR -> words.monthShort(bar.from)
        }

    /** The two fullest spheres, then the empty ones, or the smallest when none is empty. */
    fun balance(byArea: Map<Area, Int>): String {
        val sorted = byArea.entries.filter { it.value > 0 }.sortedByDescending { it.value }
        val empty = byArea.filter { it.value == 0 }.keys
        val most = sorted.take(2).joinToString(words.get(R.string.and_between)) { words.area(it.key) }
        val second =
            when {
                empty.size in 1..FEW -> words.get(R.string.balance_empty, empty.joinToString(", ") { words.area(it) })
                empty.isEmpty() && sorted.size > 2 -> words.get(R.string.balance_least, words.area(sorted.last().key))
                else -> null
            }
        return listOfNotNull(
            words.get(R.string.balance_most, most).takeIf { sorted.isNotEmpty() },
            second,
        ).joinToString(" ")
    }

    private companion object {
        const val MINUTE = 60L
        const val FEW = 3
    }
}
