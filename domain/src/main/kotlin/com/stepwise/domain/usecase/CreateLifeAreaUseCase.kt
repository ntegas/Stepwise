package com.stepwise.domain.usecase

import com.stepwise.core.common.AppResult
import com.stepwise.core.common.Clock
import com.stepwise.core.common.IdGenerator
import com.stepwise.core.model.LifeArea
import com.stepwise.core.model.LifeAreaId
import com.stepwise.core.model.SyncMetadata
import com.stepwise.domain.repository.LifeAreaRepository
import kotlinx.coroutines.flow.first

/**
 * Creates a new [LifeArea] (`/ROADMAP.md` DEV-021). [LifeArea.sortOrder] is appended after every
 * existing Life Area the caller already has — reordering afterward is [EditLifeAreaUseCase]'s
 * job, not this one's.
 */
class CreateLifeAreaUseCase(
    private val lifeAreaRepository: LifeAreaRepository,
    private val idGenerator: IdGenerator,
    private val clock: Clock,
) {
    suspend fun execute(command: CreateLifeAreaCommand): AppResult<LifeArea> =
        LifeAreaValidation.validateName(command.name).andThen {
            val existing = lifeAreaRepository.observeAll(command.userId).first()
            val lifeArea =
                LifeArea(
                    id = LifeAreaId(idGenerator.newId()),
                    userId = command.userId,
                    name = command.name,
                    icon = command.icon,
                    category = command.category,
                    sortOrder = (existing.maxOfOrNull { it.sortOrder } ?: -1) + 1,
                    archived = false,
                    sync = SyncMetadata(updatedAt = clock.now(), version = 1, deletedAt = null),
                )
            lifeAreaRepository.upsert(lifeArea).map { lifeArea }
        }
}
