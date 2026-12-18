package com.stepwise.domain.usecase

import com.stepwise.core.calculation.GoalProgressResult
import com.stepwise.core.calculation.MilestoneProgressInput
import com.stepwise.core.calculation.PeriodRange
import com.stepwise.core.calculation.frequencyProgress
import com.stepwise.core.calculation.manualProgress
import com.stepwise.core.calculation.metricProgress
import com.stepwise.core.calculation.milestonesProgress
import com.stepwise.core.calculation.targetValueProgress
import com.stepwise.core.calculation.tasksProgress
import com.stepwise.core.common.AppError
import com.stepwise.core.common.AppResult
import com.stepwise.core.model.ExecutableKind
import com.stepwise.core.model.ExecutionStatus
import com.stepwise.core.model.Goal
import com.stepwise.core.model.GoalId
import com.stepwise.core.model.GoalProgressMode
import com.stepwise.core.model.LifecycleStatus
import com.stepwise.core.model.MetricId
import com.stepwise.core.model.ProgressSourceKind
import com.stepwise.core.model.Session
import com.stepwise.core.model.UserId
import com.stepwise.domain.repository.GoalActivityLinkRepository
import com.stepwise.domain.repository.GoalRepository
import com.stepwise.domain.repository.MetricRepository
import com.stepwise.domain.repository.MilestoneRepository
import com.stepwise.domain.repository.SessionRepository
import com.stepwise.domain.repository.TaskRepository
import kotlinx.coroutines.flow.first

/**
 * Computes one Goal's progress per its own `progressMode` (`CALCULATION_ENGINE.md`'s "Goal
 * Progress, per GoalProgressMode") — the `:domain`-side half of that contract: this class does
 * every repository join, `:core:calculation`'s pure functions do every actual formula. A plain
 * one-shot `suspend fun`, not a reactive `Flow`, since nothing UI-facing consumes this yet
 * (CALCULATION_ENGINE.md's own stated scope is the calculation layer, not a new screen) — the
 * same "don't build speculative infrastructure ahead of a concrete consumer" reasoning this
 * project already applies elsewhere; a future screen that needs live updates wraps this in its
 * own reactive re-query, the same way `GetTodayAgendaUseCase` itself re-queries on every
 * `combine` tick rather than this layer trying to guess at staleness.
 *
 * `GoalProgressMode.MANUAL` (fact-only goals) reads the Goal's own existing lifecycle
 * `status` field rather than a dedicated progress field — no schema change, per the owner's
 * decision recorded in `CALCULATION_ENGINE.md`'s "MANUAL mode" section and `DEVELOPMENT_LOG.md`
 * (2026-12-15).
 */
@Suppress("LongParameterList") // Reads goal settings, linked sources and their measurement definitions.
class GetGoalProgressUseCase(
    private val goalRepository: GoalRepository,
    private val milestoneRepository: MilestoneRepository,
    private val goalActivityLinkRepository: GoalActivityLinkRepository,
    private val sessionRepository: SessionRepository,
    private val taskRepository: TaskRepository,
    private val metrics: MetricRepository,
) {
    suspend fun execute(
        userId: UserId,
        goalId: GoalId,
        period: PeriodRange,
    ): AppResult<GoalProgressResult> =
        GoalAccess.verifyOwnedGoal(goalRepository, userId, goalId).andThen { goal ->
            when (goal.progressMode) {
                GoalProgressMode.METRIC -> metricResult(goal)
                GoalProgressMode.TARGET_VALUE -> targetValueResult(goal)
                GoalProgressMode.FREQUENCY -> frequencyResult(goal, period)
                GoalProgressMode.MILESTONES -> milestonesResult(goal)
                GoalProgressMode.TASKS -> tasksResult(userId, goal)
                GoalProgressMode.MANUAL -> AppResult.Success(manualProgress(goal.status == LifecycleStatus.COMPLETED))
            }
        }

    private suspend fun metricResult(goal: Goal): AppResult<GoalProgressResult> {
        val target = goal.targetValue ?: return invalidTargetError()
        return readingsForGoal(goal).map { readings -> metricProgress(target, readings.map { it.second }) }
    }

    private suspend fun targetValueResult(goal: Goal): AppResult<GoalProgressResult> {
        val target = goal.targetValue ?: return invalidTargetError()
        return readingsForGoal(goal).map { readings ->
            val latest =
                readings.fold(null as Pair<Session, Double>?) { current, candidate ->
                    if (current == null || candidate.first.isMoreRecentThan(current.first)) candidate else current
                }
            targetValueProgress(target, latest?.second)
        }
    }

    private suspend fun frequencyResult(
        goal: Goal,
        period: PeriodRange,
    ): AppResult<GoalProgressResult> {
        val target = goal.targetValue ?: return invalidTargetError()
        return qualifyingSessionCountForGoal(goal.id, period).map { frequencyProgress(target, it) }
    }

    private suspend fun milestonesResult(goal: Goal): AppResult<GoalProgressResult> {
        val milestones = milestoneRepository.observeForGoal(goal.id).first().filterNot { it.sync.isDeleted }
        val inputs =
            milestones.map {
                MilestoneProgressInput(
                    weight = it.weight,
                    isBinary = it.isBinary,
                    completed = it.completed,
                    progressPercent = it.progressPercent,
                )
            }
        return AppResult.Success(milestonesProgress(inputs))
    }

    private suspend fun tasksResult(
        userId: UserId,
        goal: Goal,
    ): AppResult<GoalProgressResult> {
        val tasks = taskRepository.observeAll(userId).first().filter { it.goalId == goal.id && !it.archived }
        var completedCount = 0
        for (task in tasks) {
            val sessions = sessionRepository.observeForSource(ExecutableKind.TASK, task.id.value).first()
            if (sessions.any { it.status == ExecutionStatus.DONE }) completedCount++
        }
        return AppResult.Success(tasksProgress(completedCount, tasks.size))
    }

    /**
     * Every (metricId, Session) pair reachable from this Goal's linked Activities/Habits - the one
     * shared join the three formula-reading functions below all need, so none of them has to nest
     * a Session loop inside a Link loop itself (detekt's `NestedBlockDepth` caught that shape once
     * in this exact function, before it was pulled out).
     */
    private suspend fun sessionsForGoal(goalId: GoalId): List<Pair<MetricId, Session>> =
        goalActivityLinkRepository
            .observeForGoal(goalId)
            .first()
            .filterNot { it.sync.isDeleted }
            .flatMap { link ->
                sessionRepository
                    .observeForSource(link.sourceType.toExecutableKind(), link.sourceId)
                    .first()
                    .map { session -> link.metricId to session }
            }

    private suspend fun readingsForGoal(goal: Goal): AppResult<List<Pair<Session, Double>>> {
        val pairs = sessionsForGoal(goal.id)
        val ids = pairs.map { (_, session) -> session.id }.toSet()
        if (ids.isEmpty()) return AppResult.Success(emptyList())
        return metrics.getByKey(DURATION_MINUTES_METRIC_KEY).andThen { duration ->
            sessionRepository.getMetricValuesForSessions(goal.userId, ids).map { values ->
                pairs.flatMap { (metricId, session) ->
                    values[session.id]
                        .orEmpty()
                        .filter { it.metricId == metricId }
                        .filterNot {
                            session.sourceType == ExecutableKind.ACTIVITY &&
                                duration != null &&
                                it.hasPlannedDurationOnly(duration.id)
                        }.map { session to it.actualValue }
                }
            }
        }
    }

    private suspend fun qualifyingSessionCountForGoal(
        goalId: GoalId,
        period: PeriodRange,
    ): AppResult<Int> {
        // distinctBy session id, not just count(): a Goal can have more than one GoalActivityLink
        // to the same source (one per linked Metric - goal_activity_links' own uniqueness
        // constraint is on (sourceType, sourceId, goalId, metricId), not (sourceType, sourceId,
        // goalId)), so sessionsForGoal can hand back the same physical Session twice. Counting it
        // once per link would inflate FREQUENCY - caught by the DEV-019 logic reviewer.
        val count =
            sessionsForGoal(goalId)
                .map { (_, session) -> session }
                .distinctBy { it.id }
                .count { it.qualifiesForGoalFrequency(period) }
        return AppResult.Success(count)
    }
}

private fun invalidTargetError(): AppResult<GoalProgressResult> =
    AppResult.Failure(AppError.Validation("This mode requires a targetValue", field = "targetValue"))

private fun Session.isMoreRecentThan(other: Session): Boolean =
    if (date != other.date) date > other.date else sync.updatedAt > other.sync.updatedAt

internal fun Session.qualifiesForGoalFrequency(period: PeriodRange): Boolean =
    date in period && (status == ExecutionStatus.DONE || status == ExecutionStatus.PARTIAL)

internal fun ProgressSourceKind.toExecutableKind(): ExecutableKind =
    when (this) {
        ProgressSourceKind.ACTIVITY -> ExecutableKind.ACTIVITY
        ProgressSourceKind.HABIT -> ExecutableKind.HABIT
    }
