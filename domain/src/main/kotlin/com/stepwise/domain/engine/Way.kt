package com.stepwise.domain.engine

import com.stepwise.domain.model.Measure
import com.stepwise.domain.model.Metric
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate

/** A month or a year of a history. */
data class Span(
    val from: LocalDate,
    /** What was added in it, or how much there was at its end for money. */
    val value: Double,
)

data class Best(
    val from: LocalDate,
    val value: Double,
)

/**
 * The way a person has come with a goal, a deed or a list: only what grew. It knows numbers and days, never names,
 * so it reads the same for boxing, savings and anything a person thinks up.
 */
class Way(
    all: List<Gain>,
    target: Double?,
    private val today: LocalDate,
    firstDayOfWeek: DayOfWeek,
    measure: Measure,
) {
    /** Money is shown as the sum at the end of each month, everything else as what each month gave. */
    private val isSum = measure.metric == Metric.MONEY

    val value: Double = all.sumOf { it.value }
    val since: LocalDate? = all.filter { it.value > 0 }.minOfOrNull { it.day }

    /** The first entry and nothing to compare it with yet. */
    val isBeginning: Boolean =
        all
            .filter { it.value > 0 }
            .map { it.day }
            .distinct()
            .size <= 1

    /** Comparing makes sense after a month at least. */
    val isLong: Boolean = since != null && since.plusMonths(1) <= today

    val milestones: List<Milestone> = Progress.milestones(all, target, measure)

    private val gains = all.filter { !it.isStart }
    private val months: List<Span> =
        gains.groupBy { it.day.firstOfMonth() }.map { (month, list) -> Span(month, list.sumOf { it.value }) }

    /** True when there are too many months for one picture and it shows years. */
    val isByYears: Boolean = since != null && since.firstOfMonth().plusMonths(MAX_MONTHS) <= today.firstOfMonth()

    val growth: List<Span> = if (since == null) emptyList() else spans(all, since)

    /** The first and the last part of [growth]; absent until there is something to be glad about. */
    val change: Pair<Span, Span>? =
        growth
            .takeIf { isLong && it.size > 1 }
            ?.let { it.first() to it.last() }
            ?.takeIf { (first, last) -> first.value > 0 && last.value > first.value }

    val bestMonth: Best? = best(months)
    val bestWeek: Best? =
        best(
            gains.groupBy { it.day.weekStart(firstDayOfWeek) }.map { (week, list) ->
                Span(week, list.sumOf { it.value })
            },
        )

    /** The most that was done at one time. */
    val bestOnce: Best? = best(gains.map { Span(it.day, it.value) })

    private fun best(spans: List<Span>): Best? =
        spans
            .filter { it.value > 0 }
            .maxWithOrNull(
                compareBy({ it.value }, { it.from }),
            )?.let { Best(it.from, it.value) }

    private fun spans(
        all: List<Gain>,
        since: LocalDate,
    ): List<Span> {
        val start = if (isByYears) LocalDate(since.year, 1, 1) else since.firstOfMonth()
        val step = if (isByYears) MAX_MONTHS else 1
        val source = if (isSum) all else gains
        return generateSequence(start) { it.plusMonths(step) }
            .takeWhile { it <= today }
            .map { from ->
                val next = from.plusMonths(step)
                Span(from, source.filter { it.day < next && (isSum || it.day >= from) }.sumOf { it.value })
            }.toList()
            .takeLast(MAX_YEARS.takeIf { isByYears } ?: MAX_MONTHS)
    }

    companion object {
        private const val MAX_MONTHS = 12
        private const val MAX_YEARS = 8

        /** How many times more, or null when the difference is better told as a number. */
        fun ratio(
            first: Double,
            last: Double,
        ): Double? = (last / first).takeIf { first > 0 && it >= NOTICEABLE }

        private const val NOTICEABLE = 1.5
    }
}
