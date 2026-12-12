package com.stepwise.domain.usecase

import com.stepwise.core.calculation.sessionsExcludedFromCount
import com.stepwise.core.common.AppResult
import com.stepwise.core.model.ExecutableKind
import com.stepwise.core.model.MetricId
import com.stepwise.core.model.Session
import com.stepwise.core.model.SessionId
import com.stepwise.core.model.SessionMetricValue
import com.stepwise.core.model.UserId
import com.stepwise.domain.repository.SessionRepository
import kotlinx.coroutines.flow.first

/** One Activity's lifetime total, all time, no period bound (ADR-025 decision 5). */
data class LifetimePracticeEntry(
    val sourceId: String,
    val totalMinutes: Double,
)

/**
 * Lifetime practice hours (`PRODUCT_CANON.md` §79's "lifetime practice hours... in secondary
 * Progress map", `ARCHITECTURE.md` P10/P11) - the total `duration_minutes` actually measured per
 * Activity, all time. `ADR-025` decision 5: deliberately not [GetActivityStatsUseCase]'s
 * `activityStats`/`toStatsInput` reused wholesale - that helper sums *every* metric linked to a
 * Session, which would blend an unrelated metric into what this presents as hours. An untimed
 * Done action (no `duration_minutes` value ever recorded) contributes nothing (`ADR-025` decision
 * 2, the owner's own choice) - never an invented fallback. "No double-counting"
 * (`ARCHITECTURE.md`'s own `LifetimeDurationTest` name for P10) holds structurally: one Session
 * row per source+date identity (`ADR-025` decision 3's own analysis), summed exactly once here
 * regardless of whether that row's source happens to also be a Routine/Programme child.
 *
 * **Scoped to [ExecutableKind.ACTIVITY] only** (FB-W10 logic/user-flow review, HIGH): a Habit's
 * own `metricId` is freely user-chosen from the same catalog (`HabitFormViewModel`), so a Habit
 * tracked by `duration_minutes` would otherwise leak into this aggregate with no Activity title
 * to resolve against in `ProgressViewModel.loadLifetimeHours` - this screen's stated scope, per
 * `ADR-025` decision 4/5 and `ARCHITECTURE.md` §79's "Timer is Activity-only", excludes Habit/Task
 * entirely rather than silently rendering a raw id for them.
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
        val sessions =
            sessionRepository
                .observeAll(userId)
                .first()
                .filter { it.sourceType == ExecutableKind.ACTIVITY && it.eligible() }
        val sessionIds = sessions.map { it.id }.toSet()
        return sessionRepository.getMetricValuesForSessions(userId, sessionIds).map { valuesBySession ->
            sessions
                .mapNotNull { session -> session.durationMinutes(valuesBySession, durationMetricId) }
                .groupBy({ (id, _) -> id }, { (_, minutes) -> minutes })
                .map { (sourceId, values) -> LifetimePracticeEntry(sourceId, values.sum()) }
                .sortedByDescending { it.totalMinutes }
        }
    }

    private fun Session.eligible(): Boolean = !sync.isDeleted && status !in sessionsExcludedFromCount

    private fun Session.durationMinutes(
        valuesBySession: Map<SessionId, List<SessionMetricValue>>,
        durationMetricId: MetricId,
    ): Pair<String, Double>? {
        val minutes =
            valuesBySession[id]
                ?.firstOrNull { it.metricId == durationMetricId && !it.sync.isDeleted }
                ?.actualValue
        return minutes?.let { sourceId to it }
    }

    private companion object {
        const val DURATION_METRIC_KEY = "duration_minutes"
    }
}
