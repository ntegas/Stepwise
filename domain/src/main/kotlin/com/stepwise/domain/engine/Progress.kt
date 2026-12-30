package com.stepwise.domain.engine

import com.stepwise.domain.model.Data
import com.stepwise.domain.model.Goal
import com.stepwise.domain.model.Item
import com.stepwise.domain.model.ListShow
import com.stepwise.domain.model.MarkState
import com.stepwise.domain.model.Metric
import com.stepwise.domain.model.TimeEntry
import kotlinx.datetime.LocalDate

/** What one deed or a number typed by hand added to a goal on one day. */
data class Gain(
    val day: LocalDate,
    val value: Double,
    /** Null when the number was typed straight into the goal. */
    val itemId: String?,
    /** Partly done occurrences of a "how many times" goal: shown next to it, never added. */
    val partial: Int = 0,
)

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

    /** A stage is an ordinary deed; every line of a linked list is one too. */
    fun stages(goal: Goal): List<Item> =
        data.items.values
            .filter { it.goalId == goal.id && it.deletedOn == null }
            .sortedWith(compareBy({ it.createdOn }, { it.position }))
            .flatMap { if (it.isList && it.show != ListShow.Anytime) data.children(it.id) else listOf(it) }

    /** A stage that was done and then deleted still counts: what was reached never shrinks. */
    private fun deletedStages(goal: Goal): List<Item> =
        data.items.values.filter { item ->
            val list = data.parent(item)?.takeIf { it.isList && it.show != ListShow.Anytime }
            item.deletedOn != null && !item.isList && (item.goalId ?: list?.goalId) == goal.id
        }

    private fun stageGains(goal: Goal): List<Gain> =
        (stages(goal) + deletedStages(goal)).mapNotNull { stage ->
            data
                .marksOf(
                    stage.id,
                ).filter { it.state == MarkState.DONE }
                .minOfOrNull { it.day }
                ?.let { Gain(it, 1.0, stage.id) }
        }

    private fun timeGains(goal: Goal): List<Gain> =
        data.entries.values
            .filter { it.goalId == goal.id }
            .groupBy(time::wholeOf)
            .flatMap { (_, entries) -> daysOf(entries) } + typed(goal)

    /** What each day added to one occurrence: time typed later for the whole replaces what was measured before. */
    private fun daysOf(entries: List<TimeEntry>): List<Gain> {
        var before = 0L
        return entries.map { it.day }.distinct().sorted().mapNotNull { day ->
            val total = time.of(entries.filter { it.day <= day })
            val added = total - before
            before = total
            Gain(day, added / SECONDS_IN_HOUR, entries.first().unitId).takeIf { added != 0L }
        }
    }

    private fun timesGains(goal: Goal): List<Gain> =
        data.marks.values.filter { it.goalId == goal.id }.map { mark ->
            val isDone = mark.state == MarkState.DONE
            Gain(mark.day, if (isDone) 1.0 else 0.0, mark.itemId, if (isDone) 0 else 1)
        } + typed(goal)

    private fun numberGains(goal: Goal): List<Gain> =
        data.marks.values.filter { it.goalId == goal.id }.mapNotNull { mark ->
            mark.amount?.let { Gain(mark.day, it, mark.itemId) }
        } +
            typed(goal)

    private fun typed(goal: Goal): List<Gain> =
        data.goalEntries.values
            .filter { it.goalId == goal.id }
            .map { Gain(it.day, it.amount, null) }

    companion object {
        const val SECONDS_IN_HOUR = 3600.0
        private val SHARES = listOf(0.10, 0.25, 0.50, 0.75, 1.0)
        private val STEPS = listOf(1.0, 5.0, 10.0, 25.0, 50.0, 75.0, 100.0)

        /** With a target: 10, 25, 50, 75 percent and all of it. Without one: 1, 5, 10, 25, 50 and so on. */
        fun milestones(
            gains: List<Gain>,
            target: Double?,
        ): List<Milestone> {
            val total = gains.sumOf { it.value }
            val marks = if (target != null && target > 0) SHARES.map { it * target } else roundNumbers(total)
            val days = gains.groupBy { it.day }.mapValues { (_, list) -> list.sumOf { it.value } }.toSortedMap()
            return marks.distinct().map { mark ->
                Milestone(
                    mark,
                    dayReached(days, mark).takeIf {
                        total >=
                            mark - ROUNDING
                    },
                )
            }
        }

        /** All round numbers already passed and one ahead. */
        private fun roundNumbers(total: Double): List<Double> {
            val far = generateSequence(STEPS.last() * 2) { if (it < THOUSAND) it + STEPS.last() else it + THOUSAND }
            val all = STEPS.asSequence() + far
            val passed = all.takeWhile { it <= total + ROUNDING }.toList()
            return passed + all.first { it > total + ROUNDING }
        }

        private fun dayReached(
            days: Map<LocalDate, Double>,
            mark: Double,
        ): LocalDate? {
            var sum = 0.0
            return days.entries
                .firstOrNull { (_, value) ->
                    sum += value
                    sum >= mark - ROUNDING
                }?.key
        }

        private const val THOUSAND = 1000.0
        internal const val ROUNDING = 1e-6
    }
}
