package com.stepwise.domain.usecase

import com.stepwise.core.common.AppResult
import com.stepwise.core.common.Clock
import com.stepwise.core.common.IdGenerator
import com.stepwise.core.model.SyncMetadata
import com.stepwise.core.model.Vision
import com.stepwise.core.model.VisionId
import com.stepwise.domain.repository.LifeAreaRepository
import com.stepwise.domain.repository.VisionRepository

/**
 * Creates or edits a [Vision] in one Use Case rather than two — unlike Goal/Activity, a Vision
 * has no fields a caller could omit on edit ([SaveVisionCommand.content] is always given in
 * full), so there is no "every field null means unchanged" convention to split create from edit
 * around. [SaveVisionCommand.visionId] alone decides which path runs.
 */
class SaveVisionUseCase(
    private val visionRepository: VisionRepository,
    private val lifeAreaRepository: LifeAreaRepository,
    private val idGenerator: IdGenerator,
    private val clock: Clock,
) {
    suspend fun execute(command: SaveVisionCommand): AppResult<Vision> =
        if (command.visionId == null) {
            create(command)
        } else {
            edit(command.visionId, command)
        }

    private suspend fun create(command: SaveVisionCommand): AppResult<Vision> =
        CrossEntityOwnership.verifyLifeArea(lifeAreaRepository, command.userId, command.lifeAreaId).andThen {
            val vision =
                Vision(
                    id = VisionId(idGenerator.newId()),
                    userId = command.userId,
                    lifeAreaId = command.lifeAreaId,
                    content = command.content,
                    sync = SyncMetadata(updatedAt = clock.now(), version = 1, deletedAt = null),
                )
            visionRepository.upsert(vision).map { vision }
        }

    private suspend fun edit(
        visionId: VisionId,
        command: SaveVisionCommand,
    ): AppResult<Vision> =
        VisionAccess.verifyOwnedVision(visionRepository, command.userId, visionId).andThen { existing ->
            val updated = existing.copy(content = command.content, sync = existing.sync.copy(updatedAt = clock.now()))
            visionRepository.upsert(updated).map { updated }
        }
}
