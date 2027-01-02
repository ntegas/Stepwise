package com.stepwise.app.text

import com.stepwise.app.R
import com.stepwise.domain.engine.Period
import com.stepwise.domain.engine.Proud
import com.stepwise.domain.model.Area
import kotlinx.datetime.LocalDate

/** The phrases of "Статистика": what there is to be proud of and how the spheres stand. */
class StatsWords(
    private val words: Words,
    private val today: LocalDate,
) {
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
        const val FEW = 3
    }
}
