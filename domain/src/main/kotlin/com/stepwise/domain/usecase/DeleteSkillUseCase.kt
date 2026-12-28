package com.stepwise.domain.usecase

import com.stepwise.core.common.AppResult
import com.stepwise.core.common.Clock
import com.stepwise.domain.repository.SkillRepository

/**
 * Removes a [com.stepwise.core.model.Skill] — a tombstone `upsert` (`SyncMetadata.deletedAt`
 * set), same convention [DeleteMilestoneUseCase] already uses. Never touches [SkillSource] rows
 * or any Session/Activity/Goal data - a Skill is purely a user-named grouping over data that
 * already exists independently of it, so deleting one cannot lose any underlying history.
 */
class DeleteSkillUseCase(
    private val skillRepository: SkillRepository,
    private val clock: Clock,
) {
    suspend fun execute(command: DeleteSkillCommand): AppResult<Unit> =
        SkillAccess
            .verifyOwnedSkill(skillRepository, command.userId, command.skillId)
            .andThen { existing ->
                val updated = existing.copy(sync = existing.sync.copy(updatedAt = clock.now(), deletedAt = clock.now()))
                skillRepository.upsert(updated).map { }
            }
}
