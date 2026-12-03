package com.stepwise.domain.fake

import com.stepwise.core.common.AppResult
import com.stepwise.core.model.Settings
import com.stepwise.core.model.UserId
import com.stepwise.domain.repository.SettingsRepository

class FakeSettingsRepository : SettingsRepository {
    private val settingsByUser = mutableMapOf<String, Settings>()

    /** Overridable so a test can exercise a Use Case's/ViewModel's own failure-path handling. */
    var upsertResult: AppResult<Unit>? = null

    fun seed(settings: Settings) {
        settingsByUser[settings.userId.value] = settings
    }

    override suspend fun getByUserId(userId: UserId): AppResult<Settings?> =
        AppResult.Success(settingsByUser[userId.value])

    override suspend fun upsert(settings: Settings): AppResult<Unit> {
        upsertResult?.let { return it }
        settingsByUser[settings.userId.value] = settings
        return AppResult.Success(Unit)
    }
}
