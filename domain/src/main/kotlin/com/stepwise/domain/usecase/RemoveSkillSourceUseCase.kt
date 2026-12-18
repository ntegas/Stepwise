package com.stepwise.domain.usecase

import com.stepwise.core.common.AppError
import com.stepwise.core.common.AppResult
import com.stepwise.core.common.Clock
import com.stepwise.core.model.SkillSource
import com.stepwise.domain.repository.SkillRepository
import com.stepwise.domain.repository.SkillSourceRepository

/** Removes one [SkillSource] - a tombstone `upsert`, same convention [DeleteMilestoneUseCase] uses. */
class RemoveSkillSourceUseCase(
    private val skillRepository: SkillRepository,
    private val skillSourceRepository: SkillSourceRepository,
    private val clock: Clock,
) {
    suspend fun execute(command: RemoveSkillSourceCommand): AppResult<Unit> =
        SkillAccess
            .verifyOwnedSkill(skillRepository, command.userId, command.skillId)
            .andThen { loadAndVerifySource(command) }
            .andThen { existing -> tombstoneSource(existing) }

    private suspend fun loadAndVerifySource(command: RemoveSkillSourceCommand): AppResult<SkillSource> =
        skillSourceRepository.getById(command.skillSourceId).andThen { existing ->
            when {
                existing == null ->
                    AppResult.Failure(AppError.Validation("Skill source not found", field = "skillSourceId"))
                existing.skillId != command.skillId ->
                    AppResult.Failure(
                        AppError.Validation("Skill source belongs to a different Skill", field = "skillSourceId"),
                    )
                else -> AppResult.Success(existing)
            }
        }

    private suspend fun tombstoneSource(source: SkillSource): AppResult<Unit> {
        val updated = source.copy(sync = source.sync.copy(updatedAt = clock.now(), deletedAt = clock.now()))
        return skillSourceRepository.upsert(updated).map { }
    }
}
