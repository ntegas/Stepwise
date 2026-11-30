package com.stepwise.domain.usecase

import com.stepwise.core.common.AppError
import com.stepwise.core.common.AppResult
import com.stepwise.core.model.Project
import com.stepwise.core.model.ProjectId
import com.stepwise.core.model.UserId
import com.stepwise.domain.repository.ProjectRepository

/**
 * Shared ownership check for any Use Case that needs to load a [Project] and verify the caller
 * owns it before acting on it — the same `*Access` pattern [LifeAreaAccess]/[GoalAccess]
 * already established. [CrossEntityOwnership.verifyProject] covers the "is this Project
 * attachable to something else" question (optional, null-means-none); this object covers "is
 * this Project itself editable" (required, the Project's own identity).
 */
object ProjectAccess {
    suspend fun verifyOwnedProject(
        repository: ProjectRepository,
        userId: UserId,
        projectId: ProjectId,
    ): AppResult<Project> =
        repository.getById(projectId).andThen { project ->
            when {
                project == null -> AppResult.Failure(AppError.Validation("Project not found", field = "projectId"))
                project.userId != userId -> AppResult.Failure(AppError.Auth("Not authorized for this Project"))
                project.sync.isDeleted -> AppResult.Failure(AppError.Domain("Cannot modify a deleted Project"))
                else -> AppResult.Success(project)
            }
        }
}
