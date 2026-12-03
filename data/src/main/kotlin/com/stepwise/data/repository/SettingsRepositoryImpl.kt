package com.stepwise.data.repository

import com.stepwise.core.common.AppResult
import com.stepwise.core.database.SettingsDao
import com.stepwise.core.database.toDomain
import com.stepwise.core.database.toEntity
import com.stepwise.core.model.Settings
import com.stepwise.core.model.UserId
import com.stepwise.data.runCatchingDatabaseCall
import com.stepwise.domain.repository.SettingsRepository

// A thin Room wrapper, same shape as VisionRepositoryImpl/LifeAreaRepositoryImpl - no outbox
// enqueue here, matching every other simple-metadata entity's own current wiring (only
// SessionRepositoryImpl enqueues today); adding one for Settings specifically, ahead of the
// rest of this tier, would be scope creep this task doesn't need (ARCHITECTURE.md §9's own
// already-decided tier assignment doesn't require it either).
class SettingsRepositoryImpl(
    private val dao: SettingsDao,
) : SettingsRepository {
    override suspend fun getByUserId(userId: UserId): AppResult<Settings?> =
        runCatchingDatabaseCall { dao.getByUserId(userId.value)?.toDomain() }

    override suspend fun upsert(settings: Settings): AppResult<Unit> =
        runCatchingDatabaseCall { dao.upsert(settings.toEntity()) }
}
