package com.stepwise.domain.repository

import com.stepwise.core.common.AppResult
import com.stepwise.core.model.Settings
import com.stepwise.core.model.UserId

/**
 * [Settings] persistence (`ADR-021`, DEV-030) - syncs via `ARCHITECTURE.md` §9's already-decided
 * "low-risk scalar metadata" last-write-wins tier, the same path every other simple-metadata
 * field already uses, so this is a thin DAO wrapper like [VisionRepository]/[LifeAreaRepository],
 * not a new sync mechanism.
 *
 * [getByUserId] returns `null` (never a default) when no row exists yet - defaulting is a
 * policy decision with its own [com.stepwise.core.common.Clock] dependency, so it lives in
 * [com.stepwise.domain.usecase.GetSettingsUseCase], not here, matching this project's existing
 * split between `:data` (thin persistence) and `:domain` (policy).
 */
interface SettingsRepository {
    suspend fun getByUserId(userId: UserId): AppResult<Settings?>

    suspend fun upsert(settings: Settings): AppResult<Unit>
}
