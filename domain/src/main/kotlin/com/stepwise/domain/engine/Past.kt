package com.stepwise.domain.engine

import com.stepwise.domain.model.Data
import com.stepwise.domain.model.Item
import com.stepwise.domain.model.Keys
import com.stepwise.domain.model.ListShow
import com.stepwise.domain.model.Mark
import com.stepwise.domain.model.MarkState
import com.stepwise.domain.model.Measure
import com.stepwise.domain.model.Metric
import com.stepwise.domain.model.Repeat
import kotlinx.datetime.LocalDate

/** What has been done with one deed, one list, or all days of a circle taken together. */
class Past(
    private val data: Data,
    val item: Item,
) {
    private val isCircle = item.schedule.repeat is Repeat.Circle

    /** A training held in part is still a training; a deed counts only when it is done. */
    val countsPartial: Boolean = isCircle || (item.isList && item.show == ListShow.Anytime)

    private val sources: List<Item> =
        listOf(item) + if (isCircle) data.children(item.id) + data.deletedChildren(item.id) else emptyList()

    /** The newest first. */
    val marks: List<Mark> = sources.flatMap { data.marksOf(it.id) }.filter(::isOwn).sortedByDescending { it.day }

    /** Marks left from before the deed became a circle or the list "whenever I want" are not trainings of it. */
    private fun isOwn(mark: Mark): Boolean =
        when {
            mark.itemId != item.id -> mark.unit
            item.isList && item.show == ListShow.Anytime -> Keys.sessionId(mark.key) != null
            else -> true
        }

    val done: Int = marks.count { it.state == MarkState.DONE }
    val partial: Int = marks.size - done

    /** Hours of every answered occurrence, with the time of its steps. */
    val hours: List<Gain> by lazy {
        val spent = TimeSpent(data)
        marks.mapNotNull { mark ->
            // By what was written then: a step archived later does not make an old hour shorter.
            val seconds = spent.of(data.entriesOfUnit(mark.itemId, mark.key))
            Gain(mark.day, seconds / Progress.SECONDS_IN_HOUR, mark.itemId, key = mark.key).takeIf { seconds > 0 }
        }
    }

    val times: List<Gain> =
        marks.filter { countsPartial || it.state == MarkState.DONE }.map { Gain(it.day, 1.0, it.itemId, key = it.key) }

    /** A deed that usually takes time is told in hours; one timed run does not hide fifty others. */
    private val isTimed: Boolean = !countsPartial && hours.isNotEmpty() && hours.size * 2 >= marks.size
    val measure: Measure = Measure(if (isTimed) Metric.TIME else Metric.TIMES)
    val gains: List<Gain> = if (measure.metric == Metric.TIME) hours else times

    /** The day every part of the circle had been done at least once. */
    val fullCircle: LocalDate? =
        sources
            .drop(1)
            .filter { it.deletedOn == null }
            .map { day -> data.marksOf(day.id).minOfOrNull { it.day } }
            .takeIf { it.size > 1 && null !in it }
            ?.maxOfOrNull { checkNotNull(it) }

    /** How many times each line of the list has been done. */
    fun byLine(): List<Pair<Item, Int>> =
        data
            .children(item.id)
            .map { line ->
                line to data.marksOf(line.id).count { it.state == MarkState.DONE && Keys.sessionId(it.key) != null }
            }.filter { it.second > 0 }
            .sortedByDescending { it.second }
}
