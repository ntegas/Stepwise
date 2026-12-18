package com.stepwise.domain.usecase

import com.stepwise.core.common.AppResult
import com.stepwise.core.common.Clock
import com.stepwise.core.model.Skill
import com.stepwise.domain.repository.SkillRepository

/** Renames an existing [Skill] — the only mutable field besides its sources (`ADR-029`). */
class EditSkillUseCase(
    private val skillRepository: SkillRepository,
    private val clock: Clock,
) {
    suspend fun execute(command: EditSkillCommand): AppResult<Skill> =
        SkillAccess
            .verifyOwnedSkill(skillRepository, command.userId, command.skillId)
            .andThen { existing -> writeEdit(existing, command) }

    private suspend fun writeEdit(
        existing: Skill,
        command: EditSkillCommand,
    ): AppResult<Skill> =
        SkillValidation.validateTitle(command.title).andThen {
            val updated = existing.copy(title = command.title, sync = existing.sync.copy(updatedAt = clock.now()))
            skillRepository.upsert(updated).map { updated }
        }
}
