package com.stepwise.domain.usecase

import com.stepwise.core.common.AppResult
import com.stepwise.core.common.Clock
import com.stepwise.core.model.Reminder
import com.stepwise.core.model.ReminderId
import com.stepwise.core.model.UserId
import com.stepwise.domain.repository.ReminderRepository
import com.stepwise.domain.repository.ReminderScheduler

/**
 * Tombstones a [Reminder] and tells [ReminderScheduler] to drop its armed alarm (DEV-027) - the
 * same tombstone-`upsert` convention [DeleteTaskUseCase]/[DeleteSessionUseCase] already use.
 * Does **not** clear the owning Task/Habit's own `reminderId` field - the caller (Task/Habit
 * Form) is responsible for that, the same split [StopTimerUseCase]/[CompleteOccurrenceUseCase]
 * already have between "finalize this entity" and "update the thing that referenced it."
 */
class CancelReminderUseCase(
    private val reminderRepository: ReminderRepository,
    private val reminderScheduler: ReminderScheduler,
    private val clock: Clock,
) {
    suspend fun execute(
        userId: UserId,
        reminderId: ReminderId,
    ): AppResult<Unit> =
        ReminderAccess.verifyOwnedReminder(reminderRepository, userId, reminderId).andThen { existing ->
            tombstone(existing)
        }

    private suspend fun tombstone(reminder: Reminder): AppResult<Unit> {
        val tombstoned = reminder.copy(sync = reminder.sync.copy(updatedAt = clock.now(), deletedAt = clock.now()))
        return reminderRepository.upsert(tombstoned).map {
            reminderScheduler.cancel(tombstoned.id)
        }
    }
}
