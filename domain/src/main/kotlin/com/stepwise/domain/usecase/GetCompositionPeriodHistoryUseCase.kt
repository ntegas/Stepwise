package com.stepwise.domain.usecase

import com.stepwise.core.common.AppError
import com.stepwise.core.common.AppResult
import com.stepwise.core.common.Clock
import com.stepwise.core.model.ExecutionStatus
import com.stepwise.core.model.SessionId
import com.stepwise.core.model.UserId
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone

data class CompositionPeriodHistory(
    val days: List<CompositionPeriodDay>,
    val adherence: CompositionAdherence,
    val recordedExecutionIds: Set<SessionId>,
)

data class CompositionPeriodDay(
    val date: LocalDate,
    val title: String,
    val outcome: CompositionOutcome,
    val children: List<RoutineChildOutcome>,
)

data class CompositionAdherence(
    val done: Int,
    val partial: Int,
    val missed: Int,
    val pending: Int,
)

/** Reconstructs historical membership using the revision active on each calendar date. */
class GetCompositionPeriodHistoryUseCase(
    private val days: GetCompositionDayUseCase,
    private val outcomes: GetCompositionOutcomeUseCase,
    private val clock: Clock,
) {
    suspend fun execute(
        userId: UserId,
        compositionId: String,
        range: ClosedRange<LocalDate>,
        timeZone: TimeZone,
    ): AppResult<CompositionPeriodHistory> {
        val first = range.start.toEpochDays()
        val last = range.endInclusive.toEpochDays()
        return if (last < first || last - first >= MAX_PERIOD_DAYS) {
            AppResult.Failure(AppError.Validation("Choose a period of up to one year", "range"))
        } else {
            loadPeriod(userId, compositionId, range, clock.todayIn(timeZone))
        }
    }

    private suspend fun loadPeriod(
        userId: UserId,
        compositionId: String,
        range: ClosedRange<LocalDate>,
        today: LocalDate,
    ): AppResult<CompositionPeriodHistory> {
        val history = mutableListOf<CompositionPeriodDay>()
        val recorded = mutableSetOf<SessionId>()
        for (epochDay in range.start.toEpochDays()..range.endInclusive.toEpochDays()) {
            val date = LocalDate.fromEpochDays(epochDay)
            when (val result = readDay(userId, compositionId, date, today, recorded)) {
                is AppResult.Failure -> return result
                is AppResult.Success -> result.value?.let(history::add)
            }
        }
        return AppResult.Success(CompositionPeriodHistory(history, countAdherence(history, today), recorded))
    }

    private suspend fun readDay(
        userId: UserId,
        compositionId: String,
        date: LocalDate,
        today: LocalDate,
        recorded: MutableSet<SessionId>,
    ): AppResult<CompositionPeriodDay?> =
        days.execute(userId, compositionId, date).andThen { day ->
            if (day == null) {
                AppResult.Success(null)
            } else {
                outcomes.readDay(userId, day, date < today).andThen { routine ->
                    val periodDay = CompositionPeriodDay(date, day.title, routine.outcome, routine.children)
                    recordExecutions(userId, day, routine.children, recorded).map { periodDay }
                }
            }
        }

    private suspend fun recordExecutions(
        userId: UserId,
        day: CompositionDay,
        scheduled: List<RoutineChildOutcome>,
        recorded: MutableSet<SessionId>,
    ): AppResult<Unit> {
        for (row in scheduled) {
            if (row.status.isRecordedWork()) recorded += row.child.executionId()
        }
        for (child in day.onDemandChildren) {
            when (val result = outcomes.readOutcome(userId, child.target)) {
                is AppResult.Failure -> return result
                is AppResult.Success -> if (result.value.isRecordedWork()) recorded += child.target.sessionId()
            }
        }
        return AppResult.Success(Unit)
    }
}

private fun countAdherence(
    history: List<CompositionPeriodDay>,
    today: LocalDate,
): CompositionAdherence {
    val entries =
        history
            .flatMap { day ->
                day.children.map { row ->
                    val status = row.status ?: ExecutionStatus.MISSED.takeIf { day.date < today }
                    row.child.executionId() to status
                }
            }.distinctBy { it.first }
    val counts = entries.groupingBy { it.second }.eachCount()
    return CompositionAdherence(
        done = counts[ExecutionStatus.DONE] ?: 0,
        partial = counts[ExecutionStatus.PARTIAL] ?: 0,
        missed = counts[ExecutionStatus.MISSED] ?: 0,
        pending =
            counts.entries.sumOf { (status, count) ->
                if (status == null ||
                    status == ExecutionStatus.IN_PROGRESS ||
                    status == ExecutionStatus.RESCHEDULED
                ) {
                    count
                } else {
                    0
                }
            },
    )
}

private fun ExecutionStatus?.isRecordedWork(): Boolean = this == ExecutionStatus.DONE || this == ExecutionStatus.PARTIAL

private fun ScheduledChild.executionId(): SessionId = linkedSessionId ?: target.sessionId()

private const val MAX_PERIOD_DAYS = 366
