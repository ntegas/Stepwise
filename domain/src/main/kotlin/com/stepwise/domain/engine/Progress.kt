package com.stepwise.domain.engine

import com.stepwise.domain.model.Data
import com.stepwise.domain.model.Goal
import com.stepwise.domain.model.Item
import com.stepwise.domain.model.Keys
import com.stepwise.domain.model.ListShow
import com.stepwise.domain.model.Mark
import com.stepwise.domain.model.MarkState
import com.stepwise.domain.model.Measure
import com.stepwise.domain.model.Metric
import com.stepwise.domain.model.TimeEntry
import kotlinx.datetime.LocalDate
import kotlin.math.ceil

/** What one deed or a number typed by hand added to a goal on one day. */
data class Gain(
    val day: LocalDate,
    val value: Double,
    /** Null when the number was typed straight into the goal. */
    val itemId: String?,
    /** Partly done occurrences of a "how many times" goal: shown next to it, never added. */
    val partial: Int = 0,
    /** The occurrence it came from, to open and correct it. */
    val key: String? = null,
    /** The number typed by hand, to correct it. */
    val entryId: String? = null,
) {
    /** What the person already had when the goal was set: it counts, but it is not something done here. */
    val isStart: Boolean get() = entryId != null && entryId.endsWith(START)

    companion object {
        private const val START = "|start"

        fun startId(goalId: String): String = goalId + START
    }
}

data class Milestone(
    val value: Double,
    /** Null while it is still ahead. */
    val reachedOn: LocalDate?,
)

data class GoalProgress(
    val goal: Goal,
    val gains: List<Gain>,
    val target: Double?,
) {
    val value: Double get() = gains.sumOf { it.value }
    val partial: Int get() = gains.sumOf { it.partial }
    val left: Double? get() = target?.let { (it - value).coerceAtLeast(0.0) }
    val share: Double get() = target?.takeIf { it > 0 }?.let { (value / it).coerceIn(0.0, 1.0) } ?: 0.0
    val isComplete: Boolean get() = target != null && target > 0 && value >= target - Progress.ROUNDING

    /** Marked by the person, or the day the last needed bit was done. Taking that bit back takes it back too. */
    val reachedOn: LocalDate? get() = goal.reachedOn ?: metOn

    private val metOn: LocalDate? get() = target?.takeIf { isComplete }?.let { Progress.dayReached(gains, it) }
}

/** Every number about a goal comes from here, for every screen and the widget. */
class Progress(
    private val data: Data,
) {
    private val time = TimeSpent(data)

    fun of(goal: Goal): GoalProgress =
        when (goal.metric) {
            Metric.TIME -> GoalProgress(goal, timeGains(goal), goal.target)
            Metric.TIMES -> GoalProgress(goal, timesGains(goal), goal.target)
            Metric.AMOUNT, Metric.MONEY -> GoalProgress(goal, numberGains(goal), goal.target)
            Metric.STAGES -> {
                val gains = stageGains(goal)
                GoalProgress(
                    goal,
                    gains,
                    (stages(goal).map { it.id } + gains.map { it.itemId }).distinct().size.toDouble(),
                )
            }
            Metric.NONE -> GoalProgress(goal, timesGains(goal), null)
        }

    /** Deeds and lists that help the goal now. */
    fun helpers(goal: Goal): List<Item> =
        data.items.values
            .filter { it.goalId == goal.id && it.isLive }
            .sortedBy { it.position }

    /** Deeds done and time spent around a goal that counts neither: they show what it took. */
    fun helped(goal: Goal): Pair<Int, Long> {
        val done = data.marks.values.count { it.state == MarkState.DONE && isDeed(it) && isPart(it.itemId, goal) }
        return done to time.of(data.entries.values.filter { isPart(it.itemId, goal) })
    }

    /** True for a deed of the goal and for everything inside it. */
    fun isPart(
        itemId: String,
        goal: Goal,
    ): Boolean {
        val item = data.items[itemId] ?: return false
        return (sequenceOf(item) + data.ancestors(item)).any { it.goalId == goal.id }
    }

    /** Neither a step inside a deed nor the row of a list, whose lines are the deeds. */
    private fun isDeed(mark: Mark): Boolean {
        val item = data.items[mark.itemId] ?: return false
        if (isShownList(item)) return false
        return mark.unit || (Keys.sessionId(mark.key) == null && data.parent(item)?.let(::isShownList) == true)
    }

    private fun isShownList(item: Item): Boolean = item.isList && item.show != ListShow.Anytime

    /** A stage is an ordinary deed; every line of a linked list is one too, unless it helps another goal. */
    fun stages(goal: Goal): List<Item> =
        data.items.values
            .filter { it.goalId == goal.id && it.deletedOn == null }
            .sortedWith(compareBy({ it.position }, { it.createdOn }))
            .flatMap { item -> if (isShownList(item)) linesOf(item, goal) else listOf(item) }
            .distinctBy { it.id }

    /** An archived line stays a stage only when it was done: what was reached never shrinks. */
    private fun linesOf(
        list: Item,
        goal: Goal,
    ): List<Item> =
        data.childrenWithArchived(list.id).filter { line ->
            val isHere = line.goalId == null || line.goalId == goal.id
            isHere && (line.archivedOn == null || data.marksOf(line.id).any { it.state == MarkState.DONE })
        }

    /** A stage that was done and then deleted still counts: what was reached never shrinks. */
    private fun deletedStages(goal: Goal): List<Item> =
        data.items.values.filter { item ->
            val list = data.parent(item)?.takeIf(::isShownList)
            item.deletedOn != null && !item.isList && (item.goalId ?: list?.goalId) == goal.id
        }

    private fun stageGains(goal: Goal): List<Gain> =
        (stages(goal) + deletedStages(goal)).mapNotNull { stage ->
            data
                .marksOf(stage.id)
                .filter { it.state == MarkState.DONE }
                .minByOrNull { it.day }
                ?.let { Gain(it.day, 1.0, stage.id, key = it.key) }
        }

    private fun timeGains(goal: Goal): List<Gain> =
        data.entries.values
            .filter { it.goalId == goal.id }
            .let(::timeOf) + typed(goal)

    /** What [entries] add up to, occurrence by occurrence. */
    fun timeOf(entries: Collection<TimeEntry>): List<Gain> =
        entries.groupBy(time::wholeOf).flatMap { (_, inside) -> daysOf(inside) }

    /** What each day added to one occurrence: time typed later for the whole replaces what was measured before. */
    private fun daysOf(entries: List<TimeEntry>): List<Gain> {
        var before = 0L
        val first = entries.first()
        val isListRow = data.items[first.unitId]?.isList == true && Keys.sessionId(first.unitKey) == null
        val (itemId, key) = if (isListRow) first.itemId to first.key else first.unitId to first.unitKey
        return entries.map { it.day }.distinct().sorted().mapNotNull { day ->
            val total = time.of(entries.filter { it.day <= day })
            val added = total - before
            before = total
            Gain(day, added / SECONDS_IN_HOUR, itemId, key = key).takeIf { added != 0L }
        }
    }

    private fun timesGains(goal: Goal): List<Gain> =
        data.marks.values.filter { it.goalId == goal.id }.map { mark ->
            val isDone = mark.state == MarkState.DONE
            Gain(mark.day, if (isDone) 1.0 else 0.0, mark.itemId, if (isDone) 0 else 1, mark.key)
        } + typed(goal)

    private fun numberGains(goal: Goal): List<Gain> =
        data.marks.values.filter { it.goalId == goal.id }.mapNotNull { mark ->
            mark.amount?.let { Gain(mark.day, it, mark.itemId, key = mark.key) }
        } +
            typed(goal)

    private fun typed(goal: Goal): List<Gain> =
        data.goalEntries.values
            .filter { it.goalId == goal.id }
            .map { Gain(it.day, it.amount, null, entryId = it.id) }

    companion object {
        const val SECONDS_IN_HOUR = 3600.0
        private val SHARES = listOf(0.10, 0.25, 0.50, 0.75, 1.0)
        private val STEPS = listOf(1.0, 5.0, 10.0, 25.0, 50.0, 75.0, 100.0)

        /** With a target: 10, 25, 50, 75 percent and all of it. Without one: 1, 5, 10, 25, 50 and so on. */
        fun milestones(
            gains: List<Gain>,
            target: Double?,
            measure: Measure = Measure(Metric.AMOUNT),
        ): List<Milestone> {
            val sums = running(gains)
            val total = sums.lastOrNull()?.second ?: 0.0
            val share = { part: Double ->
                val mark = part * (target ?: 0.0)
                if (measure.isWhole) ceil(mark - ROUNDING) else mark
            }
            val marks = if (target != null && target > 0) SHARES.map(share).distinct() else roundNumbers(total)
            return marks.map { mark ->
                Milestone(
                    mark,
                    sums.firstOrNull { it.second >= mark - ROUNDING }?.first?.takeIf {
                        total >=
                            mark - ROUNDING
                    },
                )
            }
        }

        /** All round numbers already passed and one ahead; the larger they are, the rarer. */
        private fun roundNumbers(total: Double): List<Double> {
            val hundreds = generateSequence(STEPS.last() * 2) { it + STEPS.last() }.takeWhile { it <= THOUSAND }
            val large = generateSequence(THOUSAND) { it * TEN }.flatMap { ten -> LARGE.map { it * ten } }
            val all = STEPS.asSequence() + hundreds + large
            val passed = all.takeWhile { it <= total + ROUNDING }.toList()
            return passed + all.first { it > total + ROUNDING }
        }

        /** How much there was at the end of every day that changed it. */
        private fun running(gains: List<Gain>): List<Pair<LocalDate, Double>> {
            var sum = 0.0
            return gains.groupBy { it.day }.toSortedMap().map { (day, list) ->
                sum += list.sumOf { it.value }
                day to sum
            }
        }

        internal fun dayReached(
            gains: List<Gain>,
            mark: Double,
        ): LocalDate? = running(gains).firstOrNull { it.second >= mark - ROUNDING }?.first

        private const val THOUSAND = 1000.0
        private const val TEN = 10.0
        private val LARGE = listOf(2.5, 5.0, TEN)
        internal const val ROUNDING = 1e-6
    }
}
