package com.stepwise.domain.usecase

import com.stepwise.core.common.AppResult
import com.stepwise.core.model.ExecutableKind
import com.stepwise.core.model.ExecutionStatus
import com.stepwise.core.model.MetricId
import com.stepwise.core.model.Session
import com.stepwise.core.model.SessionId
import com.stepwise.core.model.SessionMetricValue
import com.stepwise.core.model.UserId
import com.stepwise.domain.repository.SessionRepository
import kotlinx.coroutines.flow.first

/** One source's lifetime total, all time, no period bound (ADR-025 decision 5). */
data class LifetimePracticeEntry(
    val sourceType: ExecutableKind,
    val sourceId: String,
    val totalMinutes: Double,
)

/**
 * Lifetime practice hours (`PRODUCT_CANON.md` §79's "lifetime practice hours... in secondary
 * Progress map", `ARCHITECTURE.md` P10/P11) - the total `duration_minutes` actually measured per
 * source, all time. `ADR-025` decision 5: deliberately not [GetActivityStatsUseCase]'s
 * `activityStats`/`toStatsInput` reused wholesale - that helper sums *every* metric linked to a
 * Session, which would blend an unrelated metric into what this presents as hours. An untimed
 * Done action (no `duration_minutes` value ever recorded) contributes nothing (`ADR-025` decision
 * 2, the owner's own choice) - never an invented fallback. "No double-counting"
 * (`ARCHITECTURE.md`'s own `LifetimeDurationTest` name for P10) holds structurally: one Session
 * row per source+date identity (`ADR-025` decision 3's own analysis), summed exactly once here
 * regardless of whether that row's source happens to also be a Routine/Programme child.
 */
class GetLifetimePracticeHoursUseCase(
    private val sessionRepository: SessionRepository,
    private val getMetricsUseCase: GetMetricsUseCase,
) {
    suspend fun execute(userId: UserId): AppResult<List<LifetimePracticeEntry>> =
        getMetricsUseCase.execute().first().andThen { metrics ->
            val durationMetricId = metrics.firstOrNull { it.key == DURATION_METRIC_KEY }?.id
            if (durationMetricId == null) AppResult.Success(emptyList()) else aggregate(userId, durationMetricId)
        }

    private suspend fun aggregate(
        userId: UserId,
        durationMetricId: MetricId,
    ): AppResult<List<LifetimePracticeEntry>> {
        val sessions = sessionRepository.observeAll(userId).first().filter { it.eligible() }
        val sessionIds = sessions.map { it.id }.toSet()
        return sessionRepository.getMetricValuesForSessions(userId, sessionIds).map { valuesBySession ->
            sessions
                .mapNotNull { session -> session.durationMinutes(valuesBySession, durationMetricId) }
                .groupBy({ (type, id, _) -> type to id }, { (_, _, minutes) -> minutes })
                .map { (key, values) -> LifetimePracticeEntry(key.first, key.second, values.sum()) }
                .sortedByDescending { it.totalMinutes }
        }
    }

    private fun Session.eligible(): Boolean = !sync.isDeleted && status !in excludedStatuses

    private fun Session.durationMinutes(
        valuesBySession: Map<SessionId, List<SessionMetricValue>>,
        durationMetricId: MetricId,
    ): Triple<ExecutableKind, String, Double>? {
        val minutes =
            valuesBySession[id]
                ?.firstOrNull { it.metricId == durationMetricId && !it.sync.isDeleted }
                ?.actualValue
        return minutes?.let { Triple(sourceType, sourceId, it) }
    }

    private companion object {
        const val DURATION_METRIC_KEY = "duration_minutes"
        val excludedStatuses = setOf(ExecutionStatus.CANCELLED, ExecutionStatus.IN_PROGRESS)
    }
}
