package com.stepwise.domain.usecase

import com.stepwise.core.common.AppResult
import com.stepwise.core.common.Clock
import com.stepwise.core.model.LifeArea
import com.stepwise.domain.repository.LifeAreaRepository

/**
 * Edits an existing [LifeArea] — name/icon/category/sortOrder/archived, the same "null field
 * means leave unchanged" convention [EditActivityCommand] uses. Archiving here never cascades
 * to the Goals already attached to this Life Area (`/ROADMAP.md` DEV-021's "archiving doesn't
 * delete history" criterion) — those Goals keep their own [LifeArea] reference untouched; only
 * new attachment (the Goal form's Life Area picker) is expected to hide archived areas.
 */
class EditLifeAreaUseCase(
    private val lifeAreaRepository: LifeAreaRepository,
    private val clock: Clock,
) {
    suspend fun execute(command: EditLifeAreaCommand): AppResult<LifeArea> =
        LifeAreaAccess
            .verifyOwnedLifeArea(lifeAreaRepository, command.userId, command.lifeAreaId)
            .andThen { existing -> writeEdit(existing, command) }

    private suspend fun writeEdit(
        existing: LifeArea,
        command: EditLifeAreaCommand,
    ): AppResult<LifeArea> {
        val name = command.name ?: existing.name
        return LifeAreaValidation.validateName(name).andThen {
            val updated = applyEdits(existing, name, command)
            lifeAreaRepository.upsert(updated).map { updated }
        }
    }

    private fun applyEdits(
        existing: LifeArea,
        name: String,
        command: EditLifeAreaCommand,
    ): LifeArea =
        existing.copy(
            name = name,
            icon = command.icon ?: existing.icon,
            category = command.category ?: existing.category,
            sortOrder = command.sortOrder ?: existing.sortOrder,
            archived = command.archived ?: existing.archived,
            sync = existing.sync.copy(updatedAt = clock.now()),
        )
}
