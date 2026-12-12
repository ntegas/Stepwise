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
    val onDemand: List<RecordedOnDemandAction>,
    private val past: Boolean,
) {
    fun plannedStatus(row: RoutineChildOutcome): ExecutionStatus? = adherenceStatus(row.status, past)
}

data class RecordedOnDemandAction(
    val target: CompletionTarget.OneOff,
    val status: ExecutionStatus,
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
            when (val result = readDay(userId, compositionId, date, today)) {
                is AppResult.Failure -> return result
                is AppResult.Success ->
                    result.value?.let { day ->
                        history += day
                        recorded += day.workIds()
                    }
            }
        }
        return AppResult.Success(CompositionPeriodHistory(history, countAdherence(history), recorded))
    }

    private suspend fun readDay(
        userId: UserId,
        compositionId: String,
        date: LocalDate,
        today: LocalDate,
    ): AppResult<CompositionPeriodDay?> =
        days.execute(userId, compositionId, date).andThen { day ->
            if (day == null) {
                AppResult.Success(null)
            } else {
                outcomes.readDay(userId, day, date < today).andThen { routine ->
                    readOnDemand(userId, day).map { onDemand ->
                        CompositionPeriodDay(date, day.title, routine.outcome, routine.children, onDemand, date < today)
                    }
                }
            }
        }

    private suspend fun readOnDemand(
        userId: UserId,
        day: CompositionDay,
    ): AppResult<List<RecordedOnDemandAction>> {
        val recorded = mutableListOf<RecordedOnDemandAction>()
        for (child in day.onDemandChildren) {
            when (val result = outcomes.readOutcome(userId, child.target)) {
                is AppResult.Failure -> return result
                is AppResult.Success -> {
                    val status = result.value
                    if (status != null &&
                        status.isRecordedWork()
                    ) {
                        recorded += RecordedOnDemandAction(child.target, status)
                    }
                }
            }
        }
        return AppResult.Success(recorded)
    }
}

private fun CompositionPeriodDay.workIds(): Set<SessionId> =
    buildSet {
        for (row in children) {
            if (row.status.isRecordedWork()) add(row.child.executionId())
        }
        onDemand.forEach { add(it.target.sessionId()) }
    }

private fun countAdherence(history: List<CompositionPeriodDay>): CompositionAdherence {
    val entries =
        history
            .flatMap { day ->
                day.children.map { row ->
                    val status = day.plannedStatus(row)
                    row.child.executionId() to status
                }
            }.distinctBy { it.first }
    val counts = entries.groupingBy { it.second }.eachCount()
    return CompositionAdherence(
        done = counts[ExecutionStatus.DONE] ?: 0,
        partial = counts[ExecutionStatus.PARTIAL] ?: 0,
        missed = counts[ExecutionStatus.MISSED] ?: 0,
        pending = counts[null] ?: 0,
    )
}

private fun adherenceStatus(
    status: ExecutionStatus?,
    pastDay: Boolean,
): ExecutionStatus? =
    when {
        status.isRecordedWork() || status == ExecutionStatus.MISSED -> status
        pastDay -> ExecutionStatus.MISSED
        else -> null
    }

private fun ExecutionStatus?.isRecordedWork(): Boolean = this == ExecutionStatus.DONE || this == ExecutionStatus.PARTIAL

private fun ScheduledChild.executionId(): SessionId = linkedSessionId ?: target.sessionId()

private const val MAX_PERIOD_DAYS = 366
