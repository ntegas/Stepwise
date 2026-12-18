package com.stepwise.domain.usecase

import com.stepwise.core.common.AppResult
import com.stepwise.core.model.ExecutionStatus
import com.stepwise.core.model.TaskId
import com.stepwise.core.model.UserId
import kotlinx.datetime.LocalDate

/** Today and Plan move one-off checklists without replacing their existing execution. */
suspend fun CompleteOccurrenceUseCase.rescheduleAgendaItem(
    editTask: EditTaskUseCase,
    userId: UserId,
    target: CompletionTarget,
    checklistTaskId: TaskId?,
    date: LocalDate,
): AppResult<Unit> =
    if (checklistTaskId != null) {
        editTask.execute(EditTaskCommand(userId, checklistTaskId, date = date)).map {}
    } else {
        execute(
            CompleteOccurrenceCommand(
                userId = userId,
                target = target,
                status = ExecutionStatus.RESCHEDULED,
                rescheduledToDate = date,
            ),
        ).map {}
    }
