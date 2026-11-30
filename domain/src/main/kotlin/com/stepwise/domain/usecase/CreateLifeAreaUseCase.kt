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
 *
 * **Disclosed limitation**: the read-existing-then-append is not atomic (a read-then-write
 * race, DEV-021 logic review, MEDIUM). Two concurrent creates for the same user — a double-tap
 * before the UI disables the button, or two offline devices each creating a Life Area before
 * either syncs — can both read the same snapshot and compute the same [LifeArea.sortOrder],
 * producing a tied value on two rows. Accepted for now: [LifeArea.sortOrder] is CANONICAL
 * (`core/model/.../StrategicLayer.kt`) but a tie only affects the two colliding rows' initial
 * relative order (`sortedBy` is stable), never data loss or a crash. Revisit once DEV-031
 * (Offline & Conflict Hardening) tackles simultaneous-device-write races generally, rather than
 * solving this one spot in isolation now.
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
