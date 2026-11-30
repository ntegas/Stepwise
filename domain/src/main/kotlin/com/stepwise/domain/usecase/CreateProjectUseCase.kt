package com.stepwise.domain.usecase

import com.stepwise.core.common.AppResult
import com.stepwise.core.common.Clock
import com.stepwise.core.common.IdGenerator
import com.stepwise.core.model.Project
import com.stepwise.core.model.ProjectId
import com.stepwise.core.model.SyncMetadata
import com.stepwise.domain.repository.GoalRepository
import com.stepwise.domain.repository.LifeAreaRepository
import com.stepwise.domain.repository.ProjectRepository

/**
 * Creates a new [Project] (`/ROADMAP.md` DEV-023) — verifies an attached `goalId`/`lifeAreaId`
 * belongs to the same caller first ([CrossEntityOwnership]), the same DEV-011/012/013-established
 * defense-in-depth every other optional-attachment field in this codebase already gets.
 */
class CreateProjectUseCase(
    private val projectRepository: ProjectRepository,
    private val goalRepository: GoalRepository,
    private val lifeAreaRepository: LifeAreaRepository,
    private val idGenerator: IdGenerator,
    private val clock: Clock,
) {
    suspend fun execute(command: CreateProjectCommand): AppResult<Project> =
        ProjectValidation.validateTitle(command.title).andThen {
            verifyAttachments(command).andThen {
                val project = buildProject(command)
                projectRepository.upsert(project).map { project }
            }
        }

    private suspend fun verifyAttachments(command: CreateProjectCommand): AppResult<Unit> =
        CrossEntityOwnership.verifyGoal(goalRepository, command.userId, command.goalId).andThen {
            CrossEntityOwnership.verifyLifeArea(lifeAreaRepository, command.userId, command.lifeAreaId)
        }

    private fun buildProject(command: CreateProjectCommand): Project =
        Project(
            id = ProjectId(idGenerator.newId()),
            userId = command.userId,
            goalId = command.goalId,
            lifeAreaId = command.lifeAreaId,
            title = command.title,
            archived = false,
            sync = SyncMetadata(updatedAt = clock.now(), version = 1, deletedAt = null),
        )
}
