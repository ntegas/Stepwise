package com.stepwise.domain.engine

import com.stepwise.domain.model.Area
import com.stepwise.domain.model.Data
import com.stepwise.domain.model.Goal
import com.stepwise.domain.model.Item
import com.stepwise.domain.model.Keys
import com.stepwise.domain.model.ListShow
import com.stepwise.domain.model.Mark
import com.stepwise.domain.model.MarkState
import com.stepwise.domain.model.Measure
import com.stepwise.domain.model.Metric
import com.stepwise.domain.model.Repeat
import com.stepwise.domain.model.TimeEntry
import kotlinx.datetime.LocalDate

enum class Period { WEEK, MONTH, YEAR }

/**
 * Deeds of the days from [from] to [to]. [total] holds also what was planned and not done; what is still ahead
 * today is not in it.
 */
data class Bar(
    val from: LocalDate,
    val to: LocalDate,
    val done: Int,
    val partial: Int,
    val total: Int,
)

/** One deed, circle or list on every day it stood on; null is "not done", and for today "still ahead". */
data class DeedDays(
    val item: Item,
    val area: Area?,
    val days: Map<LocalDate, MarkState?>,
    val done: Int,
    val total: Int,
)

/** Something to be proud of. A subject is a goal or a deed, and the words depend only on its measure. */
sealed interface Proud {
    data class Reached(
        val count: Int,
        val last: LocalDate,
    ) : Proud

    sealed interface About : Proud {
        val goal: Goal?
        val item: Item?
        val measure: Measure
    }

    /** A milestone passed in this period. */
    data class Passed(
        override val goal: Goal?,
        override val item: Item?,
        override val measure: Measure,
        val value: Double,
        val day: LocalDate,
    ) : About

    data class BestMonth(
        override val goal: Goal?,
        override val item: Item?,
        override val measure: Measure,
        val value: Double,
    ) : About

    data class Grew(
        override val goal: Goal?,
        override val item: Item?,
        override val measure: Measure,
        val value: Double,
        val added: Double,
    ) : About

    data class Near(
        override val goal: Goal?,
        override val item: Item?,
        override val measure: Measure,
        val value: Double,
        val next: Double,
    ) : About
}

/** Everything the page "Статистика" shows for the last 7 days, 30 days or 12 months. */
class Stats(
    private val data: Data,
    private val today: LocalDate,
    val period: Period,
) {
    private val time = TimeSpent(data)
    private val progress = Progress(data)

    val from: LocalDate =
        when (period) {
            Period.WEEK -> today.plusDays(1 - DAYS_IN_WEEK)
            Period.MONTH -> today.plusDays(1 - DAYS_IN_MONTH)
            Period.YEAR -> today.firstOfMonth().plusMonths(1 - MONTHS)
        }

    private operator fun LocalDate.invoke(): Boolean = this in from..today

    private val units: List<Mark> = data.marks.values.filter { it.unit && it.day() }

    /** The first day anything was done at all; null while there is nothing to show. */
    val since: LocalDate? = data.marks.values.minOfOrNull { it.day }

    /** The same rows that the page of a day shows. */
    private val rows: List<Pair<LocalDate, Line>> =
        Planner(data, today).let { planner ->
            daysFrom(maxOf(from, since ?: today), today).toList().flatMap { day ->
                val plan = planner.plan(day)
                // A deed that is late is already counted on its own day.
                (plan.overdue.filter { it.state != null } + plan.lines).map { day to it }
            }
        }

    /** Today is not over, so what is not done yet is not missed. */
    private val counted = rows.filter { (day, line) -> day < today || line.state != null }
    val done: Int = counted.count { it.second.isDone }
    val partial: Int = counted.count { it.second.state == MarkState.PARTIAL }
    val total: Int = counted.size

    /** Every day, or every month of the year. */
    val bars: List<Bar> =
        starts().zipWithNext { start, next ->
            val inside = counted.filter { it.first >= start && it.first < next }.map { it.second }
            val isDone = inside.count { it.isDone }
            Bar(start, next.plusDays(-1), isDone, inside.count { it.state == MarkState.PARTIAL }, inside.size)
        }

    /** What was done and how often, the most frequent first. */
    val deeds: List<DeedDays> =
        rows
            .groupBy { ownerOf(it.second).id }
            .map { (_, list) ->
                val item = ownerOf(list.first().second)
                val answered = list.filter { (day, line) -> day < today || line.state != null }
                val days = list.groupBy({ it.first }, { it.second.state }).mapValues { (_, states) -> worst(states) }
                DeedDays(item, areaOf(item, null), days, answered.count { it.second.isDone }, answered.size)
            }.filter { it.total > 0 }
            .sortedByDescending { it.total }

    val byArea: Map<Area, Int>
    val withoutArea: Int

    init {
        val areas =
            counted.map { it.second }.filter { it.isDone }.map {
                areaOf(
                    it.item,
                    data.mark(it.item.id, it.key),
                )
            }
        byArea = Area.entries.associateWith { area -> areas.count { it == area } }
        withoutArea = areas.count { it == null }
    }

    private val entries: List<TimeEntry> = data.entries.values.filter { it.day() }
    val seconds: Long = time.of(entries)

    /** Time by deed, the longest first. */
    val timeByItem: List<Pair<Item, Long>> =
        entries
            .groupBy(::ownerOf)
            .mapNotNull { (item, list) -> item?.let { it to time.of(list) } }
            .filter { it.second > 0 }
            .sortedByDescending { it.second }

    private val goalWays: List<Pair<Goal, GoalProgress>> =
        data.goals.values
            .filter { it.deletedOn == null }
            .sortedBy { it.position }
            .map { it to progress.of(it) }

    /** Goals that moved, with what this period added. */
    val goals: List<Pair<GoalProgress, Double>> =
        goalWays
            .filter { it.first.metric != Metric.NONE }
            .map { (_, all) -> all to all.gains.filter { it.day() && !it.isStart }.sumOf { it.value } }
            .filter { it.second != 0.0 }

    val proud: List<Proud> = proudOf()

    private fun isCounted(item: Item): Boolean =
        item.schedule.repeat is Repeat.Circle || (item.isList && item.show == ListShow.Anytime)

    /** The first days of the bars and the day after the last one. */
    private fun starts(): List<LocalDate> =
        when (period) {
            Period.WEEK -> List(DAYS_IN_WEEK + 1) { from.plusDays(it) }
            Period.MONTH -> List(DAYS_IN_MONTH + 1) { from.plusDays(it) }
            Period.YEAR -> List(MONTHS + 1) { from.plusMonths(it) }
        }

    /** The sphere of the goal the deed helped, then its own, then the one of what holds it. */
    private fun areaOf(
        item: Item,
        mark: Mark?,
    ): Area? =
        mark?.goalId?.let(data.goals::get)?.area
            ?: (sequenceOf(item) + data.ancestors(item)).firstNotNullOfOrNull {
                (it.goalId?.let(data.goals::get)?.area) ?: it.area
            }

    /** All days of a circle are one row, and so are the lines of a list that come once. */
    private fun ownerOf(line: Line): Item {
        val owner = data.parent(line.item)
        val isPart = line.kind == LineKind.CIRCLE_DAY || (owner?.isList == true && line.item.schedule.repeat == null)
        return owner.takeIf { isPart } ?: line.item
    }

    private fun worst(states: List<MarkState?>): MarkState? =
        when {
            states.any { it == null } -> null
            states.all { it == MarkState.DONE } -> MarkState.DONE
            else -> MarkState.PARTIAL
        }

    /** The row the person knows: "Зал" for its day "Грудь", the deed for its step. */
    private fun ownerOf(entry: TimeEntry): Item? {
        val unit = data.items[entry.unitId]
        val isRow = unit?.isList == true && Keys.sessionId(entry.unitKey) == null
        val item = (if (isRow) null else unit) ?: data.items[entry.itemId] ?: return null
        return (sequenceOf(item) + data.ancestors(item)).takeWhile { it.id == item.id || !it.isList }.last()
    }

    private fun proudOf(): List<Proud> {
        val reached = goalWays.mapNotNull { it.second.reachedOn }.filter { it() }
        val about = goalWays.flatMap { (goal, way) -> ofGoal(goal, way) } + repeated().flatMap(::ofItem)
        val isMonth = period == Period.MONTH
        val ranked =
            about.sortedBy {
                when (it) {
                    is Proud.BestMonth -> if (isMonth) 0 else LAST
                    is Proud.Passed -> 1
                    is Proud.Grew -> 2
                    else -> LAST
                }
            }
        val named = mutableSetOf<String>()
        val picked = ranked.filter { named.add(it.goal?.id ?: it.item?.goalId ?: it.item?.id.orEmpty()) }
        val first = reached.takeIf { it.isNotEmpty() }?.let { Proud.Reached(it.size, it.max()) }
        return (listOfNotNull(first) + picked).take(PROUD)
    }

    private fun ofGoal(
        goal: Goal,
        way: GoalProgress,
    ): List<Proud.About> {
        val added = way.gains.filter { it.day() && !it.isStart }.sumOf { it.value }
        if (added <= 0 || goal.metric == Metric.NONE || way.reachedOn != null) return emptyList()
        val passed =
            Progress
                .milestones(way.gains, way.target, goal.measure)
                .lastOrNull { it.reachedOn?.invoke() == true }
                ?.takeIf { goal.metric != Metric.STAGES }
        return listOfNotNull(
            passed?.let { Proud.Passed(goal, null, goal.measure, it.value, checkNotNull(it.reachedOn)) },
            Proud.Grew(goal, null, goal.measure, way.value, added),
        )
    }

    /** What comes again and again and was done in this period. */
    private fun repeated(): List<Item> =
        units
            .map { it.itemId }
            .distinct()
            .mapNotNull(
                data.items::get,
            ).map { data.parent(it)?.takeIf(::isCounted) ?: it }
            .distinct()
            .filter { it.deletedOn == null && (it.schedule.repeat != null || isCounted(it)) }

    private fun ofItem(item: Item): List<Proud.About> {
        val past = Past(data, item)
        val way = Way(past.gains, null, today, data.settings.firstDayOfWeek, past.measure)
        val best = way.bestMonth?.takeIf { way.isLong && it.from == today.firstOfMonth() }
        val passed = way.milestones.lastOrNull { it.reachedOn?.invoke() == true && it.value >= FIRST_WORTH }
        val next = way.milestones.lastOrNull { it.reachedOn == null }?.takeIf { way.value >= it.value * NEAR }
        return listOfNotNull(
            best?.let { Proud.BestMonth(null, item, past.measure, it.value) },
            passed?.let { Proud.Passed(null, item, past.measure, it.value, checkNotNull(it.reachedOn)) },
            next?.let { Proud.Near(null, item, past.measure, way.value, it.value) },
        )
    }

    private companion object {
        const val DAYS_IN_MONTH = 30
        const val MONTHS = 12
        const val PROUD = 3
        const val LAST = 3
        const val FIRST_WORTH = 5.0
        const val NEAR = 0.75
    }
}
