package com.stepwise.domain.usecase

import com.stepwise.core.common.AppError
import com.stepwise.core.common.AppResult
import com.stepwise.core.common.Clock
import com.stepwise.core.model.ProjectId
import com.stepwise.core.model.TaskId
import com.stepwise.core.model.TaskStatus
import com.stepwise.core.model.UserId
import com.stepwise.domain.repository.CompositionBatchTransaction
import com.stepwise.domain.repository.ProjectRepository
import kotlinx.coroutines.flow.first
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone

class ScheduleListTasksUseCase(
    private val projects: ProjectRepository,
    private val tasks: GetTaskInboxUseCase,
    private val editTask: EditTaskUseCase,
    private val transaction: CompositionBatchTransaction,
    private val clock: Clock,
) {
    suspend fun forToday(
        userId: UserId,
        projectId: ProjectId,
        selected: Set<TaskId>,
        zone: TimeZone,
    ): AppResult<Unit> =
        transaction.run {
            ProjectAccess.verifyOwnedProject(projects, userId, projectId).andThen { project ->
                if (project.archived || selected.isEmpty()) {
                    selectionChanged()
                } else {
                    scheduleSelected(userId, projectId, selected, clock.todayIn(zone))
                }
            }
        }

    private suspend fun scheduleSelected(
        userId: UserId,
        projectId: ProjectId,
        selected: Set<TaskId>,
        date: LocalDate,
    ): AppResult<Unit> =
        tasks.forProject(userId, projectId).first().andThen { rows ->
            val byId = rows.associateBy { it.task.id }
            val eligible = rows.filter { it.task.date == null && it.status != TaskStatus.DONE }
            val eligibleIds = eligible.mapTo(mutableSetOf()) { it.task.id }
            when {
                // A retry of an already-applied selection (the exact scenario a double-tap or a
                // request replay produces) finds every selected task already dated `date` - the
                // state the caller wanted is already true, so this is success, not a stale-selection
                // error (found by this project's own logic review: the all-or-nothing check below is
                // correct for a genuinely stale selection, but it previously also rejected this
                // harmless retry-after-success case).
                selected.all { id -> byId[id]?.task?.date == date } -> AppResult.Success(Unit)
                selected.all { it in eligibleIds } ->
                    selected.fold<TaskId, AppResult<Unit>>(AppResult.Success(Unit)) { result, id ->
                        result.andThen {
                            editTask.execute(EditTaskCommand(userId, id, date = date)).andThen { edited ->
                                if (edited.date == date) AppResult.Success(Unit) else selectionChanged()
                            }
                        }
                    }
                else -> selectionChanged()
            }
        }

    private fun selectionChanged(): AppResult.Failure =
        AppResult.Failure(AppError.Validation("Only unfinished tasks without a date can be scheduled here", "tasks"))
}
