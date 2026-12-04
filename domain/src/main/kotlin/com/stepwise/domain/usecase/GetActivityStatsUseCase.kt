package com.stepwise.domain.usecase

import com.stepwise.core.calculation.ActivityStats
import com.stepwise.core.calculation.ActivityStatsSessionInput
import com.stepwise.core.calculation.PeriodRange
import com.stepwise.core.calculation.activityStats
import com.stepwise.core.common.AppResult
import com.stepwise.core.model.ExecutableKind
import com.stepwise.core.model.Session
import com.stepwise.core.model.SessionMetricValue
import com.stepwise.core.model.UserId
import com.stepwise.domain.repository.SessionRepository
import kotlinx.coroutines.flow.first

/**
 * Planned/actual totals, session count, Execution Rate, and trend for one Activity/Habit/Task
 * over one [PeriodRange] (`CALCULATION_ENGINE.md`'s "Activity/Habit/Task period statistics") -
 * reuses [GetSessionHistoryUseCase] for the ownership check and the raw Session list, rather than
 * re-deriving the same `ExecutableKind` → `*Access` dispatch a second time, then layers this
 * task's own metric-value join and period filter on top. A plain one-shot `suspend fun`, same
 * "no reactive consumer exists yet" reasoning as [GetGoalProgressUseCase].
 */
class GetActivityStatsUseCase(
    private val getSessionHistoryUseCase: GetSessionHistoryUseCase,
    private val sessionRepository: SessionRepository,
) {
    suspend fun execute(
        userId: UserId,
        sourceType: ExecutableKind,
        sourceId: String,
        period: PeriodRange,
    ): AppResult<ActivityStats> =
        getSessionHistoryUseCase.execute(userId, sourceType, sourceId).first().andThen { allSessions ->
            val current = allSessions.filter { it.date in period }
            val previousPeriod = period.previous()
            val previous = if (previousPeriod == null) emptyList() else allSessions.filter { it.date in previousPeriod }
            val sessionIds = (current + previous).map { it.id }.toSet()
            sessionRepository.getMetricValuesForSessions(userId, sessionIds).map { values ->
                activityStats(
                    current.map { it.toStatsInput(values[it.id].orEmpty()) },
                    previous.map { it.toStatsInput(values[it.id].orEmpty()) },
                )
            }
        }
}

// internal, not private: GetLifeBalanceUseCase (DEV-022) reuses this exact Session+metric-values
// -> ActivityStatsSessionInput mapping rather than duplicating it, per
// /ANTI_ERROR_STANDARD.md's anti-duplication rule.
internal fun Session.toStatsInput(metricValues: List<SessionMetricValue>): ActivityStatsSessionInput =
    ActivityStatsSessionInput(
        status = status,
        plannedValue = if (metricValues.isEmpty()) null else metricValues.sumOf { it.plannedValue ?: 0.0 },
        actualValue = if (metricValues.isEmpty()) null else metricValues.sumOf { it.actualValue },
    )
