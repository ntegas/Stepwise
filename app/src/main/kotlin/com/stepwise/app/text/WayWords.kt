package com.stepwise.app.text

import com.stepwise.app.R
import com.stepwise.domain.engine.Best
import com.stepwise.domain.engine.DAYS_IN_WEEK
import com.stepwise.domain.engine.Past
import com.stepwise.domain.engine.Way
import com.stepwise.domain.engine.plusDays
import com.stepwise.domain.model.Measure
import com.stepwise.domain.model.Metric
import kotlinx.datetime.LocalDate
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.roundToInt

/** Phrases about how far the person has come. They depend on the measure and on numbers, never on a name. */
class WayWords(
    private val words: Words,
    private val today: LocalDate,
) {
    /** The large number: "72 часа", "€3 400", "340". A unit of the person's own goes under it. */
    fun title(
        measure: Measure,
        value: Double,
    ): String = if (measure.metric == Metric.AMOUNT) words.number(value) else words.long(measure, value)

    fun since(
        way: Way,
        before: String = "",
    ): String {
        val day = way.since
        val since =
            when (day) {
                null -> ""
                today -> words.get(R.string.since_today)
                else -> words.get(R.string.since, words.date(day, today))
            }
        return listOf(before, since).filter { it.isNotBlank() }.joinToString(SEPARATOR)
    }

    fun fact(
        way: Way,
        measure: Measure,
        currency: String,
    ): String {
        val hours = if (measure.metric == Metric.TIME) way.value else 0.0
        return when {
            way.isBeginning && way.value > 0 -> words.get(R.string.way_begun)
            hours >= DAY -> words.count(R.plurals.way_whole_days, (hours / DAY).toInt())
            way.growth.size < 2 -> ""
            measure.metric == Metric.MONEY ->
                words.get(if (way.isByYears) R.string.way_sum_years else R.string.way_sum_months, currency)
            else -> words.get(if (way.isByYears) R.string.way_years else R.string.way_months)
        }
    }

    /** "3 ч 33 мин. 7 раз полностью, 1 частично." */
    fun trainings(past: Past): String {
        val time =
            past.hours
                .sumOf { it.value }
                .takeIf { it > 0 }
                ?.let { words.exact(TIME, it) + "." }
        val whole = words.count(R.plurals.way_in_full, past.done)
        val parts = if (past.partial == 0) "$whole." else words.get(R.string.way_and_partly, whole, past.partial)
        return listOfNotNull(time, parts).joinToString(" ")
    }

    fun span(
        way: Way,
        day: LocalDate,
        isShort: Boolean,
    ): String =
        when {
            way.isByYears -> day.year.toString()
            isShort -> words.monthShort(day)
            else -> words.monthName(day)
        }

    /** The number above a bar: no unit, and no tenths once they stop mattering. */
    fun bar(value: Double): String =
        words.number(if (abs(value) >= TEN) value.roundToInt().toDouble() else floor(value * TEN + CLOSE) / TEN)

    /** "В 3 раза больше, чем в начале." or, when the difference is smaller, how much more it is. */
    fun change(
        measure: Measure,
        first: Double,
        last: Double,
    ): String {
        val more = words.get(R.string.more_by_start, words.exact(measure, last - first))
        val ratio = Way.ratio(first, last)?.takeIf { measure.metric != Metric.MONEY } ?: return more
        return words.capital(words.get(R.string.more_times_start, times(ratio)))
    }

    /** "в 3 раза", "почти в 3 раза", "в 1,6 раза" */
    fun times(ratio: Double): String {
        val near = ratio.roundToInt()
        val next = ceil(ratio).toInt()
        return when {
            ratio >= MANY -> words.count(R.plurals.in_times, ratio.toInt(), words.number(floor(ratio)))
            abs(ratio - near) < CLOSE -> words.count(R.plurals.in_times, near, words.number(near.toDouble()))
            next - ratio <= ALMOST ->
                words.get(R.string.almost, words.count(R.plurals.in_times, next, words.number(next.toDouble())))
            else -> words.get(R.string.in_times_part, words.number(floor(ratio * TEN) / TEN))
        }
    }

    fun bestMonth(best: Best): String {
        val name = words.monthName(best.from).lowercase(words.locale)
        val isNow = best.from.year == today.year && best.from.month == today.month
        return when {
            isNow -> words.get(R.string.best_now, name)
            best.from.year != today.year -> "$name ${best.from.year}"
            else -> name
        }
    }

    fun bestWeek(best: Best): String = words.range(best.from, best.from.plusDays(DAYS_IN_WEEK - 1), today)

    companion object {
        val TIME = Measure(Metric.TIME)
        private const val SEPARATOR = " · "
        private const val DAY = 24.0
        private const val TEN = 10.0
        private const val MANY = 5
        private const val CLOSE = 0.05
        private const val ALMOST = 0.2
    }
}
