package com.stepwise.domain.usecase

import com.stepwise.core.common.AppResult
import com.stepwise.core.common.Clock
import com.stepwise.core.common.IdGenerator
import com.stepwise.core.model.ActivityId
import com.stepwise.core.model.GoalId
import com.stepwise.core.model.SkillSource
import com.stepwise.core.model.SkillSourceId
import com.stepwise.core.model.SkillSourceKind
import com.stepwise.core.model.SyncMetadata
import com.stepwise.domain.repository.ActivityRepository
import com.stepwise.domain.repository.GoalRepository
import com.stepwise.domain.repository.SkillRepository
import com.stepwise.domain.repository.SkillSourceRepository

/**
 * Adds one Activity or Goal as a source feeding a [com.stepwise.core.model.Skill]'s level
 * (`ADR-029`). Verifies the referenced Activity/Goal actually belongs to the same caller first
 * ([ActivityAccess]/[GoalAccess]) - the same defense-in-depth every other optional-attachment
 * field in this codebase already gets ([CrossEntityOwnership]'s own callers).
 */
class AddSkillSourceUseCase(
    private val skillRepository: SkillRepository,
    private val skillSourceRepository: SkillSourceRepository,
    private val activityRepository: ActivityRepository,
    private val goalRepository: GoalRepository,
    private val idGenerator: IdGenerator,
    private val clock: Clock,
) {
    suspend fun execute(command: AddSkillSourceCommand): AppResult<SkillSource> =
        SkillAccess
            .verifyOwnedSkill(skillRepository, command.userId, command.skillId)
            .andThen { verifySource(command) }
            .andThen {
                val source =
                    SkillSource(
                        id = SkillSourceId(idGenerator.newId()),
                        skillId = command.skillId,
                        sourceKind = command.sourceKind,
                        sourceId = command.sourceId,
                        sync = SyncMetadata(updatedAt = clock.now(), version = 1, deletedAt = null),
                    )
                skillSourceRepository.upsert(source).map { source }
            }

    private suspend fun verifySource(command: AddSkillSourceCommand): AppResult<Unit> =
        when (command.sourceKind) {
            SkillSourceKind.ACTIVITY ->
                ActivityAccess
                    .verifyOwnedActivity(activityRepository, command.userId, ActivityId(command.sourceId))
                    .map { }
            SkillSourceKind.GOAL ->
                GoalAccess.verifyOwnedGoal(goalRepository, command.userId, GoalId(command.sourceId)).map { }
        }
}
