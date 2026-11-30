package com.stepwise.domain.usecase

import com.stepwise.core.common.AppError
import com.stepwise.core.common.AppResult

/**
 * The one place a [com.stepwise.core.model.Project]'s `title` is checked — shared between
 * [CreateProjectUseCase] and [EditProjectUseCase] so the rule can't drift between the two call
 * sites, the same reasoning [LifeAreaValidation]'s own KDoc gives for `name`.
 */
object ProjectValidation {
    fun validateTitle(title: String): AppResult<Unit> =
        if (title.isBlank()) {
            AppResult.Failure(AppError.Validation("Project title cannot be blank", field = "title"))
        } else {
            AppResult.Success(Unit)
        }
}
