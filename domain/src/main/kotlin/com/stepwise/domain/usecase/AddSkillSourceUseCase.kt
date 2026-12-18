package com.stepwise.domain.usecase

import com.stepwise.core.common.AppError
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
import kotlinx.coroutines.flow.first

/**
 * Adds one Activity or Goal as a source feeding a [com.stepwise.core.model.Skill]'s level
 * (`ADR-029`). Verifies the referenced Activity/Goal actually belongs to the same caller first
 * ([ActivityAccess]/[GoalAccess]) - the same defense-in-depth every other optional-attachment
 * field in this codebase already gets ([CrossEntityOwnership]'s own callers).
 *
 * **Rejects an exact-duplicate, non-deleted source** (same `skillId` + `sourceKind` + `sourceId`)
 * - [GetSkillLevelsUseCase] already de-dups by resolved Activity id before summing, so a duplicate
 * row can never double-count a level, but it would break `RemoveSkillSourceUseCase`'s "remove this
 * source" semantics (tombstoning one of two duplicate rows would silently leave the other live).
 * The same category of risk [LinkActivityToGoalUseCase] already guards for `GoalActivityLink`.
 * **Disclosed, not the same guarantee**: this is a check-then-write, not
 * [LinkActivityToGoalUseCase]'s atomic `insertIfNotDuplicate` (no DB transaction, no unique
 * index) - there is no CRUD UI yet for Skills (`ADR-029` decision 5) and therefore no concurrent-
 * write path that could race this check today; tracked as debt to close with the same
 * transaction+unique-index treatment before any UI ships that lets two requests for the same
 * `(skillId, sourceKind, sourceId)` run concurrently.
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
            .andThen { verifyNotDuplicate(command) }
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

    private suspend fun verifyNotDuplicate(command: AddSkillSourceCommand): AppResult<Unit> {
        val isDuplicate =
            skillSourceRepository
                .observeForSkill(command.skillId)
                .first()
                .any {
                    !it.sync.isDeleted && it.sourceKind == command.sourceKind && it.sourceId == command.sourceId
                }
        return if (isDuplicate) {
            AppResult.Failure(
                AppError.Validation("This source is already attached to this Skill", field = "sourceId"),
            )
        } else {
            AppResult.Success(Unit)
        }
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
