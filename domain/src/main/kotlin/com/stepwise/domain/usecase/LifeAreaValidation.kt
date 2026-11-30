package com.stepwise.domain.usecase

import com.stepwise.core.common.AppError
import com.stepwise.core.common.AppResult

/**
 * The one place a [com.stepwise.core.model.LifeArea]'s `name` is checked — shared between
 * [CreateLifeAreaUseCase] and [EditLifeAreaUseCase] so the rule can't drift between the two
 * call sites. No canonical doc states a non-blank rule explicitly, but a blank name would make
 * a user-created Life Area indistinguishable from every other blank one in the Life Plan
 * overview's own list (`/PRODUCT_CANON.md`'s "fully customizable" Life Areas still need *some*
 * label to display) — the same narrow, disclosed-rather-than-invented default
 * [GoalValidation]'s own `targetValue`/`unit` pairing rule is.
 */
object LifeAreaValidation {
    fun validateName(name: String): AppResult<Unit> =
        if (name.isBlank()) {
            AppResult.Failure(AppError.Validation("Life Area name cannot be blank", field = "name"))
        } else {
            AppResult.Success(Unit)
        }
}
