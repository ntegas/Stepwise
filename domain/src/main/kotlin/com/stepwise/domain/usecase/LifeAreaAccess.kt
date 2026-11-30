package com.stepwise.domain.usecase

import com.stepwise.core.common.AppError
import com.stepwise.core.common.AppResult
import com.stepwise.core.model.LifeArea
import com.stepwise.core.model.LifeAreaId
import com.stepwise.core.model.UserId
import com.stepwise.domain.repository.LifeAreaRepository

/**
 * Shared ownership check for any Use Case that needs to load a [LifeArea] and verify the
 * caller owns it before acting on it — the same `*Access` pattern [GoalAccess]/[ActivityAccess]
 * already established. [CrossEntityOwnership.verifyLifeArea] covers the "is this Life Area
 * attachable to something else" question (optional, null-means-none); this object covers "is
 * this Life Area itself editable" (required, the Life Area's own identity).
 */
object LifeAreaAccess {
    suspend fun verifyOwnedLifeArea(
        repository: LifeAreaRepository,
        userId: UserId,
        lifeAreaId: LifeAreaId,
    ): AppResult<LifeArea> =
        repository.getById(lifeAreaId).andThen { lifeArea ->
            when {
                lifeArea == null -> AppResult.Failure(AppError.Validation("Life Area not found", field = "lifeAreaId"))
                lifeArea.userId != userId -> AppResult.Failure(AppError.Auth("Not authorized for this Life Area"))
                lifeArea.sync.isDeleted -> AppResult.Failure(AppError.Domain("Cannot modify a deleted Life Area"))
                else -> AppResult.Success(lifeArea)
            }
        }
}
