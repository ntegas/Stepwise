package com.stepwise.feature.vision

import com.stepwise.core.model.LifeArea
import com.stepwise.core.model.LifeAreaId

/** Create vs. Edit — [Edit.lifeAreaId] is the only thing distinguishing the two beyond pre-filled fields. */
sealed interface LifeAreaFormMode {
    data object Create : LifeAreaFormMode

    data class Edit(
        val lifeAreaId: LifeAreaId,
    ) : LifeAreaFormMode
}

/**
 * `:feature:vision`'s own Create/Edit Life Area form state — the same shape
 * `GoalFormUiState`/`GoalFormViewModel` already established: field-level `*Error` flags drive
 * inline validation, [hasError] is a save-time failure resolved to a fixed localized string by
 * the screen rather than a raw [com.stepwise.core.common.AppError] message.
 */
data class LifeAreaFormUiState(
    val mode: LifeAreaFormMode = LifeAreaFormMode.Create,
    val name: String = "",
    val icon: String = "",
    val category: String = "",
    val archived: Boolean = false,
    val nameError: Boolean = false,
    val isSubmitting: Boolean = false,
    val hasError: Boolean = false,
    val saved: Boolean = false,
)

internal fun LifeAreaFormUiState.copyFrom(lifeArea: LifeArea): LifeAreaFormUiState =
    copy(
        name = lifeArea.name,
        icon = lifeArea.icon ?: "",
        category = lifeArea.category ?: "",
        archived = lifeArea.archived,
    )
