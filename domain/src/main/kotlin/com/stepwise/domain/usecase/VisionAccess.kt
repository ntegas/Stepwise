package com.stepwise.domain.usecase

import com.stepwise.core.common.AppError
import com.stepwise.core.common.AppResult
import com.stepwise.core.model.UserId
import com.stepwise.core.model.Vision
import com.stepwise.core.model.VisionId
import com.stepwise.domain.repository.VisionRepository

/**
 * Shared ownership check for any Use Case that needs to load a [Vision] and verify the caller
 * owns it before acting on it — the same `*Access` pattern [GoalAccess]/[ActivityAccess]
 * already established.
 */
object VisionAccess {
    suspend fun verifyOwnedVision(
        repository: VisionRepository,
        userId: UserId,
        visionId: VisionId,
    ): AppResult<Vision> =
        repository.getById(visionId).andThen { vision ->
            when {
                vision == null -> AppResult.Failure(AppError.Validation("Vision not found", field = "visionId"))
                vision.userId != userId -> AppResult.Failure(AppError.Auth("Not authorized for this Vision"))
                vision.sync.isDeleted -> AppResult.Failure(AppError.Domain("Cannot modify a deleted Vision"))
                else -> AppResult.Success(vision)
            }
        }
}
