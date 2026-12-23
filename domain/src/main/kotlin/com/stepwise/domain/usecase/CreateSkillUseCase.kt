package com.stepwise.domain.usecase

import com.stepwise.core.common.AppError
import com.stepwise.core.common.AppResult
import com.stepwise.core.common.Clock
import com.stepwise.core.common.IdGenerator
import com.stepwise.core.model.Skill
import com.stepwise.core.model.SkillId
import com.stepwise.core.model.SyncMetadata
import com.stepwise.domain.repository.SkillRepository

/** Creates a new [Skill] (`ADR-029`) — just a title; its level is never set here, only read. */
class CreateSkillUseCase(
    private val skillRepository: SkillRepository,
    private val idGenerator: IdGenerator,
    private val clock: Clock,
) {
    suspend fun execute(command: CreateSkillCommand): AppResult<Skill> =
        SkillValidation.validateTitle(command.title).andThen {
            val skill =
                Skill(
                    id = SkillId(idGenerator.newId()),
                    userId = command.userId,
                    title = command.title,
                    sync = SyncMetadata(updatedAt = clock.now(), version = 1, deletedAt = null),
                )
            skillRepository.upsert(skill).map { skill }
        }
}

object SkillValidation {
    fun validateTitle(title: String): AppResult<Unit> =
        if (title.isBlank()) {
            AppResult.Failure(AppError.Validation("Skill title cannot be blank", field = "title"))
        } else {
            AppResult.Success(Unit)
        }
}
