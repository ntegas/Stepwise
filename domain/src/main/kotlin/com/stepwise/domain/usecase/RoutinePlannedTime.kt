package com.stepwise.domain.usecase

import com.stepwise.core.common.AppError
import com.stepwise.core.common.AppResult
import com.stepwise.core.model.CompositionPlacement
import com.stepwise.core.model.ExecutableKind
import com.stepwise.core.model.ExecutionStatus
import com.stepwise.core.model.MetricId
import com.stepwise.core.model.RoutineTimeTracking
import com.stepwise.core.model.Session
import com.stepwise.core.model.SessionMetricValue
import com.stepwise.domain.repository.MetricRepository
import com.stepwise.domain.repository.SessionRepository

/** Stores a planned commitment without attributing it to measured time or a second Session. */
class RoutinePlannedTime(
    private val metrics: MetricRepository,
) {
    internal suspend fun entries(
        placement: CompositionPlacement,
        status: ExecutionStatus,
    ): AppResult<List<MetricEntry>> {
        if (placement.timeTracking != RoutineTimeTracking.PLANNED || status != ExecutionStatus.DONE) {
            return AppResult.Success(emptyList())
        }
        val minutes = placement.plannedMinutes
        return if (placement.sourceType != ExecutableKind.ACTIVITY || minutes == null || minutes <= 0) {
            AppResult.Failure(AppError.Validation("A planned duration needs positive minutes", "plannedMinutes"))
        } else {
            durationMetricId().map { id ->
                listOf(MetricEntry(metricId = id, plannedValue = minutes.toDouble(), actualValue = 0.0))
            }
        }
    }

    internal suspend fun hasProtectedDetails(
        sessions: SessionRepository,
        session: Session,
    ): AppResult<Boolean> {
        if (session.hasNotesOrTimer()) return AppResult.Success(true)
        return sessions.getMetricValuesForSession(session.id).andThen { stored ->
            val values = stored.filterNot { it.sync.isDeleted }
            val single = values.singleOrNull()
            when {
                values.isEmpty() -> AppResult.Success(false)
                session.sourceType != ExecutableKind.ACTIVITY || single == null -> AppResult.Success(true)
                single.actualValue != 0.0 || (single.plannedValue ?: 0.0) <= 0.0 -> AppResult.Success(true)
                else -> durationMetricId().map { id -> !single.hasPlannedDurationOnly(id) }
            }
        }
    }

    private suspend fun durationMetricId(): AppResult<MetricId> =
        metrics.getByKey(DURATION_MINUTES_METRIC_KEY).andThen { metric ->
            metric?.let { AppResult.Success(it.id) }
                ?: AppResult.Failure(AppError.Validation("The duration metric is unavailable", "plannedMinutes"))
        }
}

/** Activity duration stored as a planned amount with no measured minutes. */
fun SessionMetricValue.hasPlannedDurationOnly(durationMetricId: MetricId): Boolean =
    metricId == durationMetricId && !sync.isDeleted && actualValue == 0.0 && (plannedValue ?: 0.0) > 0.0

internal const val DURATION_MINUTES_METRIC_KEY = "duration_minutes"
