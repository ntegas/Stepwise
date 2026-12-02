package com.stepwise.data.repository

import com.stepwise.core.common.AppResult
import com.stepwise.core.database.ReminderDao
import com.stepwise.core.database.toDomain
import com.stepwise.core.database.toEntity
import com.stepwise.core.model.Reminder
import com.stepwise.core.model.ReminderId
import com.stepwise.core.model.UserId
import com.stepwise.data.runCatchingDatabaseCall
import com.stepwise.domain.repository.ReminderRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/**
 * Local-only, same shape as [TaskRepositoryImpl]/[HabitRepositoryImpl] (DEV-027) - no outbox
 * enqueue, matching how this codebase already treats Task/Habit (only [SessionRepositoryImpl]
 * pushes to the sync outbox, since only Session is progress-affecting). A [Reminder] not yet
 * syncing across a user's own multiple devices is therefore the same pre-existing, disclosed
 * class of gap Task/Habit already have, not a new one this task introduces.
 */
class ReminderRepositoryImpl(
    private val dao: ReminderDao,
) : ReminderRepository {
    override fun observeAll(userId: UserId): Flow<List<Reminder>> =
        dao.observeAll(userId.value).map { entities -> entities.map { it.toDomain() } }

    override suspend fun getById(id: ReminderId): AppResult<Reminder?> =
        runCatchingDatabaseCall { dao.getById(id.value)?.toDomain() }

    override suspend fun upsert(reminder: Reminder): AppResult<Unit> =
        runCatchingDatabaseCall { dao.upsert(reminder.toEntity()) }
}
