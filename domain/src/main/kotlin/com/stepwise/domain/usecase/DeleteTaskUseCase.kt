package com.stepwise.domain.usecase

import com.stepwise.core.common.AppResult
import com.stepwise.core.common.Clock
import com.stepwise.core.model.ReminderId
import com.stepwise.core.model.Task
import com.stepwise.core.model.TaskId
import com.stepwise.core.model.UserId
import com.stepwise.domain.repository.TaskRepository

/**
 * Removes a [Task] (`/ROADMAP.md` DEV-025, `/PRODUCT_CANON.md` §17's "удалить" action from
 * Inbox) - a tombstone `upsert` (`SyncMetadata.deletedAt` set), the same convention
 * [DeleteMilestoneUseCase]/[UnlinkActivityFromGoalUseCase] already use for this exact shape.
 * Never touches a Session: `ExecutableKind.TASK` sources point at a Task's id, and a tombstoned
 * Task is still a valid, resolvable id - deleting one does not retroactively invalidate any
 * Session already logged against it.
 *
 * **Also cancels the Task's own [com.stepwise.core.model.Reminder], if it has one** (DEV-027
 * review panel, HIGH): a tombstoned Task still has its own `date`/`time` fields intact, so
 * without this a reminder for already-deleted data would fire exactly as before - not a narrow
 * race, 100% reproducible on every direct delete.
 */
class DeleteTaskUseCase(
    private val taskRepository: TaskRepository,
    private val cancelReminderUseCase: CancelReminderUseCase,
    private val clock: Clock,
) {
    suspend fun execute(
        userId: UserId,
        taskId: TaskId,
    ): AppResult<Unit> =
        TaskAccess.verifyOwnedTask(taskRepository, userId, taskId).andThen { existing ->
            tombstone(existing).andThen { cancelReminderIfAny(userId, existing.reminderId) }
        }

    private suspend fun tombstone(task: Task): AppResult<Unit> {
        val updated = task.copy(sync = task.sync.copy(updatedAt = clock.now(), deletedAt = clock.now()))
        return taskRepository.upsert(updated).map { }
    }

    // A reminder-cancel failure (e.g. it was already cancelled/deleted some other way) never
    // blocks the Task delete itself from succeeding - there's nothing left to do in that case.
    private suspend fun cancelReminderIfAny(
        userId: UserId,
        reminderId: ReminderId?,
    ): AppResult<Unit> {
        if (reminderId == null) return AppResult.Success(Unit)
        cancelReminderUseCase.execute(userId, reminderId)
        return AppResult.Success(Unit)
    }
}
