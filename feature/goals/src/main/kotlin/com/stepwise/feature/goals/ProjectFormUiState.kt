package com.stepwise.feature.goals

import com.stepwise.core.model.Goal
import com.stepwise.core.model.GoalId
import com.stepwise.core.model.LifeArea
import com.stepwise.core.model.LifeAreaId
import com.stepwise.core.model.Project
import com.stepwise.core.model.ProjectId

/** Create vs. Edit — [Edit.projectId] is the only thing distinguishing the two beyond pre-filled fields. */
sealed interface ProjectFormMode {
    data object Create : ProjectFormMode

    data class Edit(
        val projectId: ProjectId,
    ) : ProjectFormMode
}

/**
 * `:feature:goals`' own Create/Edit Project form state — the same shape
 * [LifeAreaFormUiState][com.stepwise.feature.vision.LifeAreaFormUiState] already established:
 * field-level `*Error` flags drive inline validation, [hasError] is a save-time failure resolved
 * to a fixed localized string by the screen. [goals]/[lifeAreas] back the optional attachment
 * pickers — the same "load picker options once, hold them in state" shape [GoalFormUiState]
 * already uses for its own Life Area/Project pickers (the reverse direction of this same
 * bidirectional optional pointer).
 */
data class ProjectFormUiState(
    val mode: ProjectFormMode = ProjectFormMode.Create,
    val title: String = "",
    val goalId: GoalId? = null,
    val lifeAreaId: LifeAreaId? = null,
    val archived: Boolean = false,
    val goals: List<Goal> = emptyList(),
    val lifeAreas: List<LifeArea> = emptyList(),
    val titleError: Boolean = false,
    val isSubmitting: Boolean = false,
    val hasError: Boolean = false,
    val saved: Boolean = false,
)

internal fun ProjectFormUiState.copyFrom(project: Project): ProjectFormUiState =
    copy(
        title = project.title,
        goalId = project.goalId,
        lifeAreaId = project.lifeAreaId,
        archived = project.archived,
    )
