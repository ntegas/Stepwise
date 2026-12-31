package com.stepwise.domain.engine

import com.stepwise.domain.model.Data
import com.stepwise.domain.model.Item
import com.stepwise.domain.model.Keys
import com.stepwise.domain.model.Mark
import com.stepwise.domain.model.MarkState
import com.stepwise.domain.model.Move
import com.stepwise.domain.model.Repeat
import com.stepwise.domain.model.Until
import kotlinx.datetime.LocalDate

/** One day of a circle placed on the calendar. [key] stays the same when the day is moved. */
data class CircleDay(
    val step: Item,
    val key: String,
    val day: LocalDate,
)

/**
 * "Спина, Грудь, Ноги, Плечи, then two days of rest". Where the circle stands is read from the marks:
 * the last trained day decides what comes next, so a missed day moves everything by one day and nothing
 * drops out. A partly done training counts as held.
 */
class Circle(
    private val data: Data,
    private val item: Item,
    private val today: LocalDate,
) {
    private val rest = (item.schedule.repeat as? Repeat.Circle)?.restDays ?: 0
    private val steps: List<Item> = data.children(item.id).filter { it.pausedOn == null }.ifEmpty { listOf(item) }
    private val pending: List<Pair<Item, Move>> =
        steps
            .flatMap { step -> data.movesOf(step.id).map { step to it } }
            // A longer training keeps its day, so it is not a moved one.
            .filter { (step, move) -> (move.shift || move.toDay != keyDate(move)) && !isHeld(step, move) }

    /** Trainings planned for today and later, in order. Days already behind are in the history. */
    fun ahead(until: LocalDate): List<CircleDay> {
        val passed = lastPassed()
        val left = timesLeft()
        val stray = pending.filter { (_, move) -> !move.shift && passed != null && keyDate(move) <= passed.day }
        val result = stray.map { (step, move) -> CircleDay(step, move.key, shown(move)) }.toMutableList()
        walk(passed, until, stray.map { it.second }.toSet()).take(left).forEach(result::add)
        return result.filter { it.day <= until }.sortedBy { it.day }
    }

    fun on(day: LocalDate): List<CircleDay> = ahead(day).filter { it.day == day }

    fun next(): CircleDay? = ahead(today.plusDays(LOOK_AHEAD)).firstOrNull()

    private data class Passed(
        val index: Int,
        val day: LocalDate,
    )

    private fun walk(
        passed: Passed?,
        until: LocalDate,
        used: Set<Move>,
    ): Sequence<CircleDay> =
        sequence {
            val spent = used.toMutableSet()
            var index = passed?.let { (it.index + 1) % steps.size } ?: 0
            // A start put later than the last training holds the circle until then.
            val start = Recurrence.startOf(item)
            var day = maxOf(passed?.let { dayAfter(it) } ?: start, start, today)
            while (day <= until && isAllowed(day)) {
                val step = steps[index]
                val move = pending.firstOrNull { (at, it) -> at.id == step.id && it !in spent }?.second
                val place = move?.let(::shown) ?: day
                yield(CircleDay(step, move?.key ?: Keys.day(day), place))
                move?.let(spent::add)
                day =
                    when {
                        move == null -> dayAfter(Passed(index, day))
                        move.shift -> dayAfter(Passed(index, place))
                        // Its place in the circle is already behind or is today; the others do not wait for it.
                        else -> maxOf(day, dayAfter(Passed(index, minOf(day, keyDate(move)))))
                    }
                index = (index + 1) % steps.size
            }
        }

    private fun dayAfter(passed: Passed): LocalDate =
        passed.day.plusDays(if (passed.index == steps.lastIndex) 1 + rest else 1)

    /** The latest training that was held. Its own date counts, unless the rest of the circle was shifted. */
    private fun lastPassed(): Passed? =
        steps
            .flatMapIndexed { index, step -> data.marksOf(step.id).mapNotNull { passedOf(index, it) } }
            .maxWithOrNull(compareBy({ it.day }, { it.index }))

    private fun passedOf(
        index: Int,
        mark: Mark,
    ): Passed? {
        val date = Keys.dateOf(mark.key) ?: return null
        val move = data.move(mark.itemId, mark.key)
        return when {
            move == null || !move.shift -> Passed(index, date)
            isHeld(steps[index], move) -> Passed(index, maxOf(mark.day, date))
            else -> null
        }
    }

    /** A moved training is over when it is done, or when it was at least begun on its new day. */
    private fun isHeld(
        step: Item,
        move: Move,
    ): Boolean {
        val mark = data.mark(step.id, move.key) ?: return false
        return mark.state == MarkState.DONE || (mark.day >= move.toDay && mark.day < today)
    }

    private fun shown(move: Move): LocalDate = maxOf(move.toDay, today)

    private fun keyDate(move: Move): LocalDate = Keys.dateOf(move.key) ?: move.toDay

    private fun isAllowed(day: LocalDate): Boolean =
        (item.schedule.until as? Until.Date)?.let { day <= it.last } ?: true

    private fun timesLeft(): Int {
        val times = item.schedule.until as? Until.Times ?: return Int.MAX_VALUE
        return (times.count - steps.sumOf { data.marksOf(it.id).size }).coerceAtLeast(0)
    }

    private companion object {
        const val LOOK_AHEAD = 60
    }
}
