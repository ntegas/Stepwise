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
import kotlinx.datetime.LocalDate

data class PracticeYear(
    val year: Int,
    val entries: List<LifetimePracticeEntry>,
)

private data class TimedPractice(
    val date: LocalDate,
    val sourceId: String,
    val minutes: Double,
)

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
    suspend fun execute(userId: UserId): AppResult<List<LifetimePracticeEntry>> = readings(userId).map { it.totals() }

    suspend fun byYear(userId: UserId): AppResult<List<PracticeYear>> =
        readings(userId).map { readings ->
            readings
                .groupBy { it.date.year }
                .map { (year, data) -> PracticeYear(year, data.totals()) }
                .sortedByDescending { it.year }
        }

    private fun List<TimedPractice>.totals(): List<LifetimePracticeEntry> =
        groupBy { it.sourceId }
            .map { (id, rows) -> LifetimePracticeEntry(id, rows.sumOf { it.minutes }) }
            .sortedByDescending { it.totalMinutes }

    private suspend fun readings(userId: UserId): AppResult<List<TimedPractice>> =
        getMetricsUseCase.execute().first().andThen { metrics ->
            val durationMetricId = metrics.firstOrNull { it.key == DURATION_METRIC_KEY }?.id
            if (durationMetricId == null) AppResult.Success(emptyList()) else aggregate(userId, durationMetricId)
        }

    private suspend fun aggregate(
        userId: UserId,
        durationMetricId: MetricId,
    ): AppResult<List<TimedPractice>> {
        val sessions =
            sessionRepository
                .observeAll(userId)
                .first()
                .filter { it.sourceType == ExecutableKind.ACTIVITY && it.eligible() }
        val sessionIds = sessions.map { it.id }.toSet()
        return sessionRepository.getMetricValuesForSessions(userId, sessionIds).map { valuesBySession ->
            sessions
                .mapNotNull { session -> session.durationMinutes(valuesBySession, durationMetricId) }
        }
    }

    private fun Session.eligible(): Boolean = !sync.isDeleted && status !in sessionsExcludedFromCount

    private fun Session.durationMinutes(
        valuesBySession: Map<SessionId, List<SessionMetricValue>>,
        durationMetricId: MetricId,
    ): TimedPractice? {
        val minutes =
            valuesBySession[id]
                ?.firstOrNull { it.metricId == durationMetricId && !it.sync.isDeleted }
                ?.actualValue
        return minutes?.let { TimedPractice(date, sourceId, it) }
    }

    private companion object {
        const val DURATION_METRIC_KEY = "duration_minutes"
    }
}
