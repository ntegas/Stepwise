package com.stepwise.domain.usecase

import com.stepwise.core.common.AppError
import com.stepwise.core.common.AppResult
import com.stepwise.core.common.Clock
import com.stepwise.core.model.GoalId
import com.stepwise.core.model.Milestone
import com.stepwise.domain.repository.GoalRepository
import com.stepwise.domain.repository.MilestoneRepository

/**
 * Removes a [Milestone] (`/ROADMAP.md` DEV-023) — a tombstone `upsert` (`SyncMetadata.deletedAt`
 * set), not a second delete path, same convention [UnlinkActivityFromGoalUseCase] already uses
 * for the identical "remove this row" shape. Never touches a Session: a Milestone is never a
 * Session's own `source` (`ExecutableKind` only has `TASK`/`ACTIVITY`/`HABIT`), so deleting one
 * cannot lose Session history by construction — `/ROADMAP.md` DEV-023's own "deletion doesn't
 * lose Sessions" completion criterion holds here without any cascade logic to write.
 */
class DeleteMilestoneUseCase(
    private val goalRepository: GoalRepository,
    private val milestoneRepository: MilestoneRepository,
    private val clock: Clock,
) {
    suspend fun execute(command: DeleteMilestoneCommand): AppResult<Unit> =
        GoalAccess
            .verifyOwnedGoal(goalRepository, command.userId, command.goalId)
            .andThen { loadAndVerifyMilestone(command) }
            .andThen { existing -> tombstoneMilestone(existing) }

    private suspend fun loadAndVerifyMilestone(command: DeleteMilestoneCommand): AppResult<Milestone> =
        milestoneRepository.getById(command.milestoneId).andThen { existing ->
            verifyBelongsToGoal(existing, command.goalId)
        }

    private fun verifyBelongsToGoal(
        milestone: Milestone?,
        goalId: GoalId,
    ): AppResult<Milestone> =
        when {
            milestone == null -> AppResult.Failure(AppError.Validation("Milestone not found", field = "milestoneId"))
            milestone.goalId != goalId ->
                AppResult.Failure(AppError.Validation("Milestone belongs to a different Goal", field = "milestoneId"))
            else -> AppResult.Success(milestone)
        }

    private suspend fun tombstoneMilestone(milestone: Milestone): AppResult<Unit> {
        val updated = milestone.copy(sync = milestone.sync.copy(updatedAt = clock.now(), deletedAt = clock.now()))
        return milestoneRepository.upsert(updated).map { }
    }
}
