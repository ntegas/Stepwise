package com.stepwise.domain.fake

import com.stepwise.core.common.AppResult
import com.stepwise.core.model.Reminder
import com.stepwise.core.model.ReminderId
import com.stepwise.core.model.UserId
import com.stepwise.domain.repository.ReminderRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map

class FakeReminderRepository : ReminderRepository {
    private val reminders = MutableStateFlow<Map<String, Reminder>>(emptyMap())

    fun seed(reminder: Reminder) {
        reminders.value = reminders.value + (reminder.id.value to reminder)
    }

    override fun observeAll(userId: UserId): Flow<List<Reminder>> =
        reminders.map { all -> all.values.filter { it.userId == userId } }

    override suspend fun getById(id: ReminderId): AppResult<Reminder?> = AppResult.Success(reminders.value[id.value])

    override suspend fun upsert(reminder: Reminder): AppResult<Unit> {
        reminders.value = reminders.value + (reminder.id.value to reminder)
        return AppResult.Success(Unit)
    }
}
