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
import kotlinx.datetime.daysUntil

enum class Period { WEEK, MONTH, YEAR }

/** Deeds done and partly done between two days. */
data class Bar(
    val from: LocalDate,
    val to: LocalDate,
    val done: Int,
    val partial: Int,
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
    val done: Int = units.count { it.state == MarkState.DONE }
    val partial: Int = units.size - done

    /** The first day anything was done at all; null while there is nothing to show. */
    val since: LocalDate? = data.marks.values.minOfOrNull { it.day }

    /** How many deeds were done in the same number of days before. */
    val before: Int =
        from.plusDays(-(from.daysUntil(today) + 1)).let { start ->
            data.marks.values.count { it.unit && it.state == MarkState.DONE && it.day >= start && it.day < from }
        }

    val bars: List<Bar> =
        starts().zipWithNext { start, next ->
            val inside = units.filter { it.day >= start && it.day < next }
            val isDone = inside.count { it.state == MarkState.DONE }
            Bar(start, next.plusDays(-1), isDone, inside.size - isDone)
        }

    /** How many deeds were done on each day that had any. */
    val days: Map<LocalDate, Int> = units.filter { it.state == MarkState.DONE }.groupingBy { it.day }.eachCount()

    val byArea: Map<Area, Int>
    val withoutArea: Int

    init {
        val areas = units.filter { it.state == MarkState.DONE }.map(::areaOf)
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

    /** Trainings and lists "whenever I want": how many times they were done in full and in part. */
    val lists: List<Triple<Item, Int, Int>> =
        data.items.values
            .filter { it.deletedOn == null && isCounted(it) }
            .map { item ->
                val marks = Past(data, item).marks.filter { it.day() }
                Triple(item, marks.count { it.state == MarkState.DONE }, marks.count { it.state != MarkState.DONE })
            }.filter { it.second + it.third > 0 }
            .sortedByDescending { it.second + it.third }

    val proud: List<Proud> = proudOf()

    private fun isCounted(item: Item): Boolean =
        item.schedule.repeat is Repeat.Circle || (item.isList && item.show == ListShow.Anytime)

    /** The first days of the bars and the day after the last one. */
    private fun starts(): List<LocalDate> =
        when (period) {
            Period.WEEK -> List(DAYS_IN_WEEK + 1) { from.plusDays(it) }
            Period.MONTH -> List(WEEKS) { from.plusDays(it * DAYS_IN_WEEK) } + today.plusDays(1)
            Period.YEAR -> List(MONTHS + 1) { from.plusMonths(it) }
        }

    /** The sphere of the goal the deed helped, then its own, then the one of what holds it. */
    private fun areaOf(mark: Mark): Area? {
        val item = data.items[mark.itemId]
        val chain = listOfNotNull(item) + item?.let { data.ancestors(it).toList() }.orEmpty()
        return mark.goalId?.let(data.goals::get)?.area
            ?: chain.firstNotNullOfOrNull { (it.goalId?.let(data.goals::get)?.area) ?: it.area }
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
        val about = goalWays.flatMap { (goal, way) -> ofGoal(goal, way) } + deeds().flatMap(::ofItem)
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
    private fun deeds(): List<Item> =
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
        const val WEEKS = 4
        const val MONTHS = 12
        const val PROUD = 3
        const val LAST = 3
        const val FIRST_WORTH = 5.0
        const val NEAR = 0.75
    }
}
