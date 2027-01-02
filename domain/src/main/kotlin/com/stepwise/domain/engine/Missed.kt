package com.stepwise.domain.engine

import com.stepwise.domain.model.Data
import com.stepwise.domain.model.Item
import com.stepwise.domain.model.Keys
import com.stepwise.domain.model.ListShow
import com.stepwise.domain.model.Schedule
import kotlinx.datetime.LocalDate
import java.util.concurrent.ConcurrentHashMap

/** What was planned for a past day and got no answer there. */
internal class Missed(
    private val data: Data,
) {
    /** Occurrences of a repeating [item] that stood on [day] and were neither marked nor moved away. */
    fun keys(
        item: Item,
        day: LocalDate,
    ): List<String> {
        val own =
            Keys
                .day(
                    day,
                ).takeIf { Recurrence.occursOn(item, day) && (data.move(item.id, it)?.toDay ?: day) == day }
        val moved = data.movesOf(item.id).filter { it.toDay == day && it.key != Keys.ONCE }.map { it.key }
        return (listOfNotNull(own) + moved).distinct().filter { data.mark(item.id, it) == null }
    }

    private val circles = ConcurrentHashMap<Pair<String, Schedule>, Map<LocalDate, List<CircleDay>>>()

    /** The same walk answers for every day, so it is done once. */
    fun ofCircle(
        item: Item,
        today: LocalDate,
    ): Map<LocalDate, List<CircleDay>> = circles.getOrPut(item.id to item.schedule) { Circle(data, item, today).missed }

    /** False from the day on which the item, or what holds it, was put away. */
    fun couldCome(
        item: Item,
        day: LocalDate,
    ): Boolean =
        (sequenceOf(item) + data.ancestors(item)).all { at ->
            at.deletedOn == null && listOfNotNull(at.archivedOn, at.pausedOn).all { day < it }
        }
}

/** The list that stands on a day as one row with its lines inside. */
internal fun Data.shownList(item: Item): Item? =
    parent(item)?.takeIf { it.isList && (it.show is ListShow.Parts || it.show == ListShow.All) }
