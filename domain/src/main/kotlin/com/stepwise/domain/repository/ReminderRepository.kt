package com.stepwise.domain.repository

import com.stepwise.core.common.AppResult
import com.stepwise.core.model.Reminder
import com.stepwise.core.model.ReminderId
import com.stepwise.core.model.UserId
import kotlinx.coroutines.flow.Flow

/**
 * [Reminder] persistence (DEV-027) — mirrors [TaskRepository]'s own shape. [observeAll] exists
 * for [com.stepwise.domain.usecase.RescheduleAllRemindersUseCase]'s one-shot `.first()` read
 * after a device reboot (`ADR-019`), the same "a continuous [Flow] a one-shot caller just reads
 * once" pattern [RecurrenceOccurrenceRepository.getAllForRule] already documents for a
 * comparable reason.
 */
interface ReminderRepository {
    fun observeAll(userId: UserId): Flow<List<Reminder>>

    suspend fun getById(id: ReminderId): AppResult<Reminder?>

    suspend fun upsert(reminder: Reminder): AppResult<Unit>
}
