package com.stepwise.domain.usecase

import com.stepwise.core.common.AppResult
import com.stepwise.core.common.Clock
import com.stepwise.core.model.Project
import com.stepwise.domain.repository.GoalRepository
import com.stepwise.domain.repository.LifeAreaRepository
import com.stepwise.domain.repository.ProjectRepository

/**
 * Edits an existing [Project] — title/goalId/lifeAreaId/archived, the same "null field means
 * leave unchanged" convention [EditLifeAreaCommand] uses. Re-verifies [goalId][EditProjectCommand.goalId]/
 * [lifeAreaId][EditProjectCommand.lifeAreaId] ownership on the resulting Project the same way
 * [EditTaskUseCase] does, since an edit can re-point either of them. Archiving here never
 * cascades to the Tasks already attached to this Project (same reasoning [EditLifeAreaUseCase]'s
 * own KDoc gives for Goals attached to an archived Life Area) — those Tasks keep their own
 * [Project] reference untouched; only new attachment is expected to hide archived Projects.
 */
class EditProjectUseCase(
    private val projectRepository: ProjectRepository,
    private val goalRepository: GoalRepository,
    private val lifeAreaRepository: LifeAreaRepository,
    private val clock: Clock,
) {
    suspend fun execute(command: EditProjectCommand): AppResult<Project> =
        ProjectAccess
            .verifyOwnedProject(projectRepository, command.userId, command.projectId)
            .andThen { existing -> writeEdit(existing, command) }

    private suspend fun writeEdit(
        existing: Project,
        command: EditProjectCommand,
    ): AppResult<Project> {
        val title = command.title ?: existing.title
        return ProjectValidation.validateTitle(title).andThen {
            verifyAttachments(command).andThen {
                val updated = applyEdits(existing, title, command)
                projectRepository.upsert(updated).map { updated }
            }
        }
    }

    private suspend fun verifyAttachments(command: EditProjectCommand): AppResult<Unit> =
        CrossEntityOwnership.verifyGoal(goalRepository, command.userId, command.goalId).andThen {
            CrossEntityOwnership.verifyLifeArea(lifeAreaRepository, command.userId, command.lifeAreaId)
        }

    private fun applyEdits(
        existing: Project,
        title: String,
        command: EditProjectCommand,
    ): Project =
        existing.copy(
            title = title,
            goalId = command.goalId ?: existing.goalId,
            lifeAreaId = command.lifeAreaId ?: existing.lifeAreaId,
            archived = command.archived ?: existing.archived,
            sync = existing.sync.copy(updatedAt = clock.now()),
        )
}
