package com.stepwise.domain.fake

import com.stepwise.core.common.AppResult
import com.stepwise.core.model.Composition
import com.stepwise.core.model.CompositionKind
import com.stepwise.core.model.CompositionRevision
import com.stepwise.core.model.CompositionRevisionAtDate
import com.stepwise.core.model.UserId
import com.stepwise.domain.repository.CompositionRepository
import com.stepwise.domain.repository.SaveCompositionRevisionCommand
import kotlinx.datetime.LocalDate

class FakeCompositionRepository(
    private val byOwner: Map<UserId, List<Composition>> = emptyMap(),
) : CompositionRepository {
    override suspend fun getAll(userId: UserId): AppResult<List<Composition>> =
        AppResult.Success(byOwner[userId].orEmpty())

    override suspend fun getRoutineIds(userId: UserId): AppResult<List<String>> =
        AppResult.Success(byOwner[userId].orEmpty().filter { it.kind == CompositionKind.ROUTINE }.map { it.id })

    override suspend fun getRevisionAtDate(
        userId: UserId,
        compositionId: String,
        date: LocalDate,
    ): AppResult<CompositionRevisionAtDate?> {
        val groups = byOwner[userId].orEmpty()
        val composition = groups.firstOrNull { it.id == compositionId } ?: return AppResult.Success(null)
        val eligible = composition.revisions.filter { it.effectiveOn <= date }
        val revision = eligible.maxByOrNull { it.effectiveOn }
        return AppResult.Success(revision?.let { CompositionRevisionAtDate(compositionId, composition.kind, it) })
    }

    override suspend fun saveNextRevision(command: SaveCompositionRevisionCommand): AppResult<CompositionRevision> =
        error("This test fixture only supports reading compositions")
}
