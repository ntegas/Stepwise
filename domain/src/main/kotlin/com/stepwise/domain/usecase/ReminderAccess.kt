package com.stepwise.domain.usecase

import com.stepwise.core.common.AppError
import com.stepwise.core.common.AppResult
import com.stepwise.core.model.Reminder
import com.stepwise.core.model.ReminderId
import com.stepwise.core.model.UserId
import com.stepwise.domain.repository.ReminderRepository

/**
 * Shared ownership check for any Use Case that needs to load a [Reminder] and verify the caller
 * owns it (DEV-027) — the same `*Access` pattern [TaskAccess]/[HabitAccess]/[GoalAccess] already
 * established.
 */
object ReminderAccess {
    suspend fun verifyOwnedReminder(
        repository: ReminderRepository,
        userId: UserId,
        reminderId: ReminderId,
    ): AppResult<Reminder> =
        repository.getById(reminderId).andThen { reminder ->
            when {
                reminder == null -> AppResult.Failure(AppError.Validation("Reminder not found", field = "reminderId"))
                reminder.userId != userId -> AppResult.Failure(AppError.Auth("Not authorized for this Reminder"))
                reminder.sync.isDeleted -> AppResult.Failure(AppError.Domain("Cannot modify a deleted Reminder"))
                else -> AppResult.Success(reminder)
            }
        }
}
