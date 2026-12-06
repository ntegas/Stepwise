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
    byOwner: Map<UserId, List<Composition>> = emptyMap(),
) : CompositionRepository {
    // Mutable per instance so saveNextRevision below can append without re-seeding the whole
    // fixture - every reader still sees the constructor-supplied seed first, same as before.
    private val byOwner: MutableMap<UserId, MutableList<Composition>> =
        byOwner.mapValues { it.value.toMutableList() }.toMutableMap()

    override suspend fun getAll(userId: UserId): AppResult<List<Composition>> =
        AppResult.Success(byOwner[userId].orEmpty())

    override suspend fun getRoutineIds(userId: UserId): AppResult<List<String>> =
        idsFor(userId, CompositionKind.ROUTINE)

    override suspend fun getProgrammeIds(userId: UserId): AppResult<List<String>> =
        idsFor(userId, CompositionKind.PROGRAMME)

    private fun idsFor(
        userId: UserId,
        kind: CompositionKind,
    ): AppResult<List<String>> = AppResult.Success(byOwner[userId].orEmpty().filter { it.kind == kind }.map { it.id })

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

    // A real saveNextRevision schedules the new revision for the next calendar day (ADR-023's
    // own cutover rule, which needs a Clock this fixture doesn't have). Effective immediately
    // (a far-past date) instead, so a test can read its own write back at any date it queries -
    // every existing caller here only ever reads, so nothing relies on the cutover delay.
    override suspend fun saveNextRevision(command: SaveCompositionRevisionCommand): AppResult<CompositionRevision> {
        val revision = CompositionRevision(EFFECTIVE_IMMEDIATELY, command.title, command.placements)
        val owned = byOwner.getOrPut(command.userId) { mutableListOf() }
        val existing = owned.firstOrNull { it.id == command.compositionId }
        if (existing == null) {
            owned.add(Composition(command.compositionId, command.kind, listOf(revision)))
        } else {
            owned[owned.indexOf(existing)] = existing.copy(revisions = existing.revisions + revision)
        }
        return AppResult.Success(revision)
    }

    private companion object {
        val EFFECTIVE_IMMEDIATELY = LocalDate(1970, 1, 1)
    }
}
