package com.stepwise.domain.usecase

import com.stepwise.core.common.AppError
import com.stepwise.core.common.AppResult
import com.stepwise.core.model.Skill
import com.stepwise.core.model.SkillId
import com.stepwise.core.model.UserId
import com.stepwise.domain.repository.SkillRepository

/** Shared ownership check for any Use Case that loads a [Skill] and verifies the caller owns it. */
object SkillAccess {
    suspend fun verifyOwnedSkill(
        repository: SkillRepository,
        userId: UserId,
        skillId: SkillId,
    ): AppResult<Skill> =
        repository.getById(skillId).andThen { skill ->
            when {
                skill == null -> AppResult.Failure(AppError.Validation("Skill not found", field = "skillId"))
                skill.userId != userId -> AppResult.Failure(AppError.Auth("Not authorized for this Skill"))
                skill.sync.isDeleted -> AppResult.Failure(AppError.Domain("Cannot modify a deleted Skill"))
                else -> AppResult.Success(skill)
            }
        }
}
