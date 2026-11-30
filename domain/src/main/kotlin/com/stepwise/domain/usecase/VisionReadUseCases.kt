package com.stepwise.domain.usecase

import com.stepwise.core.common.AppError
import com.stepwise.core.common.AppResult
import com.stepwise.core.model.LifeArea
import com.stepwise.core.model.LifeAreaId
import com.stepwise.core.model.UserId
import com.stepwise.core.model.Vision
import com.stepwise.domain.repository.LifeAreaRepository
import com.stepwise.domain.repository.VisionRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map

/**
 * Mirrors [GetLifeAreasUseCase]'s exact read pattern for [Vision] — a caller may hold more than
 * one (the whole-life Vision plus one per [com.stepwise.core.model.LifeArea]), so this always
 * returns the full list; picking out the whole-life one or a specific area's is the caller's job
 * (filter by [Vision.lifeAreaId] being null vs. a given id).
 */
class GetVisionsUseCase(
    private val visionRepository: VisionRepository,
) {
    fun execute(userId: UserId): Flow<AppResult<List<Vision>>> =
        visionRepository
            .observeAll(userId)
            .map<List<Vision>, AppResult<List<Vision>>> { AppResult.Success(it) }
            .catch { cause ->
                emit(AppResult.Failure(AppError.Unexpected(cause.message ?: "Failed to load visions", cause)))
            }
}

/**
 * The Life Area form's (DEV-021) own single-item read, routed through
 * [LifeAreaAccess.verifyOwnedLifeArea] rather than filtering [GetLifeAreasUseCase]'s whole list —
 * the same [GetGoalByIdUseCase]/[GoalAccess] pattern this mirrors, including the "not found" and
 * "belongs to someone else" cases staying indistinguishable to the caller.
 */
class GetLifeAreaByIdUseCase(
    private val lifeAreaRepository: LifeAreaRepository,
) {
    suspend fun execute(
        userId: UserId,
        lifeAreaId: LifeAreaId,
    ): AppResult<LifeArea> = LifeAreaAccess.verifyOwnedLifeArea(lifeAreaRepository, userId, lifeAreaId)
}
