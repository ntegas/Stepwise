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
 * "Спина, Грудь, Ноги, Плечи, then two days of rest", day after day from the start. A training that was not done
 * stays on its own day and the next one comes as planned; only the person moves it, alone or with all that follow.
 * A training done on another day than planned sets the circle going from there.
 */
class Circle(
    private val data: Data,
    private val item: Item,
    private val today: LocalDate,
) {
    private val rest = (item.schedule.repeat as? Repeat.Circle)?.restDays ?: 0
    private val steps: List<Item> = data.children(item.id).filter { it.pausedOn == null }.ifEmpty { listOf(item) }
    private val held: List<Held> =
        steps
            .flatMapIndexed { index, step ->
                data.marksOf(step.id).mapNotNull { mark -> Keys.dateOf(mark.key)?.let { Held(index, it, mark) } }
            }.sortedBy { it.date }

    private val heldOn: Map<LocalDate, List<Held>> = held.groupBy { it.date }

    /** Days that were moved, not only made longer, and not answered yet, by step. */
    private val moved: Map<String, List<Move>> =
        steps.associate { step ->
            step.id to data.movesOf(step.id).filter { it.toDay != keyDate(it) && data.mark(step.id, it.key) == null }
        }

    private data class Held(
        val index: Int,
        val date: LocalDate,
        val mark: Mark,
    )

    /** [base] is the day from which the circle goes on; [isOpen] is false for what has its answer. */
    private data class Place(
        val at: CircleDay,
        val base: LocalDate,
        val isOpen: Boolean,
    )

    /** Trainings still to do today and later, in order. */
    fun ahead(until: LocalDate): List<CircleDay> =
        open(until).filter { it.day in today..until }.sortedBy { it.day }.toList()

    fun on(day: LocalDate): List<CircleDay> = ahead(day).filter { it.day == day }

    /** What stood on past days and was neither done nor moved away. */
    val missed: Map<LocalDate, List<CircleDay>> by lazy {
        open(today.plusDays(-1))
            .filter { it.day < today && data.mark(it.step.id, it.key) == null }
            .groupBy { it.day }
    }

    fun next(): CircleDay? = ahead(today.plusDays(LOOK_AHEAD)).firstOrNull()

    private fun open(until: LocalDate): Sequence<CircleDay> {
        // A later training may have been moved to an earlier day.
        val last = moved.values.flatten().maxOfOrNull(::keyDate) ?: until
        return walk(maxOf(until, last)).filter { it.isOpen }.map { it.at }
    }

    private fun walk(until: LocalDate): Sequence<Place> =
        sequence {
            val spent = mutableSetOf<String>()
            var from = Recurrence.startOf(item)
            var (index, day) = begin(from)
            var left = (item.schedule.until as? Until.Times)?.count ?: Int.MAX_VALUE
            while (left > 0) {
                val known = heldIn(from, day, index, spent)
                index = known?.index ?: index
                day = known?.date ?: day
                if (day > until || !isAllowed(day)) break
                val place = placeOf(index, day, spent)
                if (place != null) {
                    yield(place)
                    spent += Mark.idOf(place.at.step.id, place.at.key)
                    // What was missed does not use up one of "24 раза".
                    if (!place.isOpen || place.at.day >= today) left--
                    from = place.base.plusDays(1)
                    day = dayAfter(index, place.base)
                    index = next(index)
                } else {
                    day = day.plusDays(1)
                }
            }
        }

    /** A start put later than the last training holds the circle until then. */
    private fun begin(start: LocalDate): Pair<Int, LocalDate> {
        val before = held.lastOrNull { it.date < start } ?: return 0 to start
        return next(before.index) to maxOf(start, dayAfter(before.index, before.date))
    }

    /** The first training held since [from]; on one day the one that was planned for it comes first. */
    private fun heldIn(
        from: LocalDate,
        day: LocalDate,
        index: Int,
        spent: Set<String>,
    ): Held? {
        val near =
            daysFrom(from, day).firstNotNullOfOrNull { at ->
                heldOn[at]?.filter { it.mark.id !in spent }?.ifEmpty { null }
            } ?: return null
        return near.firstOrNull { it.index == index } ?: near.first()
    }

    /** Null when this step already stands for this very day: it was moved from here a moment ago. */
    private fun placeOf(
        index: Int,
        day: LocalDate,
        spent: Set<String>,
    ): Place? {
        val step = steps[index]
        val own = Mark.idOf(step.id, Keys.day(day))
        // The circle may have been shifted since the day was moved, then the move has the key of an earlier day.
        val late = moved[step.id].orEmpty().filter { Mark.idOf(step.id, it.key) !in spent && keyDate(it) < day }
        val move = data.moves[own].takeIf { own !in spent } ?: late.minByOrNull(::keyDate)
        if (move == null && own in spent) return null
        val key = move?.key ?: Keys.day(day)
        val mark = data.mark(step.id, key)
        val isOpen = mark == null || move != null && waits(mark, move)
        val base =
            when {
                move == null || !move.shift -> day
                isOpen -> move.toDay
                else -> maxOf(checkNotNull(mark).day, keyDate(move))
            }
        // A longer training keeps its day, so it is not a moved one.
        val isMoved = move != null && move.toDay != keyDate(move)
        return Place(CircleDay(step, key, if (isMoved) move.toDay else day), base, isOpen)
    }

    /** Begun on its own day, and the rest of it was moved. */
    private fun waits(
        mark: Mark,
        move: Move,
    ): Boolean = mark.state == MarkState.PARTIAL && mark.day < move.toDay && move.toDay != keyDate(move)

    private fun next(index: Int): Int = (index + 1) % steps.size

    private fun dayAfter(
        index: Int,
        day: LocalDate,
    ): LocalDate = day.plusDays(if (index == steps.lastIndex) 1 + rest else 1)

    private fun keyDate(move: Move): LocalDate = Keys.dateOf(move.key) ?: move.toDay

    private fun isAllowed(day: LocalDate): Boolean =
        (item.schedule.until as? Until.Date)?.let { day <= it.last } ?: true

    private companion object {
        const val LOOK_AHEAD = 60
    }
}
