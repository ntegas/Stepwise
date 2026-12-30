package com.stepwise.domain.engine

import com.stepwise.domain.model.Data
import com.stepwise.domain.model.Goal
import com.stepwise.domain.model.MarkState
import com.stepwise.domain.model.Measure
import com.stepwise.domain.model.Metric
import kotlinx.datetime.LocalDate

/** What stands under a deed right after it is done: how far the person has come. */
data class Cheer(
    /** Null when the deed has no goal and only its own times are counted. */
    val goal: Goal?,
    val value: Double,
    /** A milestone passed by this very mark; it gets the large panel. */
    val milestone: Milestone?,
    val next: Milestone?,
    /** The first gain, shown only when there is something to compare it with. */
    val first: Double?,
) {
    companion object {
        fun of(
            data: Data,
            line: Line,
            today: LocalDate,
        ): Cheer? {
            val mark = data.mark(line.item.id, line.key)?.takeIf { it.state == MarkState.DONE } ?: return null
            val goal = mark.goalId?.let(data.goals::get) ?: timeGoal(data, line)
            return if (goal == null) ofDeed(data, line, today) else ofGoal(Progress(data).of(goal), line, today)
        }

        private fun timeGoal(
            data: Data,
            line: Line,
        ): Goal? = data.entriesOfUnit(line.item.id, line.key).firstNotNullOfOrNull { it.goalId }?.let(data.goals::get)

        private fun ofGoal(
            progress: GoalProgress,
            line: Line,
            today: LocalDate,
        ): Cheer? {
            if (progress.goal.metric == Metric.NONE ||
                progress.goal.metric == Metric.STAGES ||
                progress.value <= 0
            ) {
                return null
            }
            val gain = progress.gains.filter { it.itemId == line.item.id && it.day == today }.sumOf { it.value }
            return cheer(progress.goal, progress.gains, progress.target, gain).takeIf { gain > 0 }
        }

        /** Without a goal only round numbers are worth a word: 5, 10, 25 times. */
        private fun ofDeed(
            data: Data,
            line: Line,
            today: LocalDate,
        ): Cheer? {
            val gains =
                data
                    .marksOf(
                        line.item.id,
                    ).filter { it.state == MarkState.DONE }
                    .map { Gain(it.day, 1.0, line.item.id) }
            return cheer(null, gains, null, 1.0).takeIf {
                it.milestone != null &&
                    it.value > 1 &&
                    gains.any { gain -> gain.day == today }
            }
        }

        private fun cheer(
            goal: Goal?,
            gains: List<Gain>,
            target: Double?,
            gain: Double,
        ): Cheer {
            val value = gains.sumOf { it.value }
            val marks = Progress.milestones(gains, target, goal?.measure ?: Measure(Metric.TIMES))
            val passed = marks.lastOrNull { it.reachedOn != null && it.value > value - gain + ROUNDING }
            val steps = gains.filter { it.value > 0 && !it.isStart }
            val start = steps.minByOrNull { it.day }?.value
            return Cheer(
                goal,
                value,
                passed,
                marks.firstOrNull { it.reachedOn == null },
                start?.takeIf { steps.size > 1 },
            )
        }

        private const val ROUNDING = 1e-6
    }
}
