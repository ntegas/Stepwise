package com.stepwise.domain.fake

import com.stepwise.core.common.AppError
import com.stepwise.core.common.AppResult
import com.stepwise.core.model.Composition
import com.stepwise.core.model.CompositionKind
import com.stepwise.core.model.CompositionRevision
import com.stepwise.core.model.CompositionRevisionAtDate
import com.stepwise.core.model.RoutineDayAdjustment
import com.stepwise.core.model.RoutineDayMove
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

    private val moves = mutableMapOf<UserId, MutableList<RoutineDayMove>>()

    override suspend fun getAll(userId: UserId): AppResult<List<Composition>> =
        AppResult.Success(byOwner[userId].orEmpty())

    override suspend fun getRoutineIds(userId: UserId): AppResult<List<String>> =
        idsFor(userId, CompositionKind.ROUTINE)

    override suspend fun getProgrammeIds(userId: UserId): AppResult<List<String>> =
        idsFor(userId, CompositionKind.PROGRAMME)

    private fun idsFor(
        userId: UserId,
        kind: CompositionKind,
    ): AppResult<List<String>> =
        AppResult.Success(
            byOwner[userId]
                .orEmpty()
                .filter {
                    it.kind == kind && !it.archived
                }.map { it.id },
        )

    override suspend fun setRoutineArchived(
        userId: UserId,
        routineId: String,
        archived: Boolean,
        today: LocalDate,
    ): AppResult<Unit> {
        val owned = byOwner[userId] ?: return AppResult.Failure(AppError.Auth("Routine unavailable"))
        val index = owned.indexOfFirst { it.id == routineId && it.kind == CompositionKind.ROUTINE }
        return if (index < 0) {
            AppResult.Failure(AppError.Auth("Routine unavailable"))
        } else {
            owned[index] = owned[index].copy(archived = archived)
            AppResult.Success(Unit)
        }
    }

    override suspend fun routineDayAdjustment(
        userId: UserId,
        routineId: String,
        date: LocalDate,
    ): AppResult<RoutineDayAdjustment> {
        val candidates = moves[userId].orEmpty().filter { it.routineId == routineId }
        return AppResult.Success(
            RoutineDayAdjustment(
                outgoing = candidates.singleOrNull { it.from == date },
                incoming =
                    candidates.singleOrNull {
                        it.to ==
                            date
                    },
            ),
        )
    }

    override suspend fun routineDayMoves(userId: UserId): AppResult<List<RoutineDayMove>> =
        AppResult.Success(moves[userId].orEmpty().toList())

    override suspend fun saveRoutineDayMoves(
        userId: UserId,
        moves: List<RoutineDayMove>,
        restored: Set<RoutineDayMove>,
    ): AppResult<Unit> {
        val saved = this.moves.getOrPut(userId) { mutableListOf() }
        val origins = moves.map { it.routineId to it.from }.toSet()
        saved.removeAll { (it.routineId to it.from) in origins }
        saved.addAll(moves.filterNot { it in restored })
        return AppResult.Success(Unit)
    }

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
    //
    // Disclosed fidelity gap vs. CompositionRepositoryImpl.saveNextRevision (FB-W07 security
    // review): the real implementation also rejects a placement whose source entity the caller
    // doesn't own (isOwnedPlacement) - this fixture has no FakeActivityRepository/
    // FakeTaskRepository/FakeHabitRepository/FakeRecurrenceRuleRepository wiring to replicate
    // that cross-repository check, so it accepts any placement a command supplies. No existing
    // test here constructs a command with a placement it doesn't own, so nothing is masked
    // today, but a future test asserting that specific rejection must do so against the real
    // Room-backed repository (data/src/test), not this fake.
    override suspend fun saveNextRevision(command: SaveCompositionRevisionCommand): AppResult<CompositionRevision> {
        val owned = byOwner.getOrPut(command.userId) { mutableListOf() }
        val existing = owned.firstOrNull { it.id == command.compositionId }
        if (existing != null && existing.kind != command.kind) {
            return AppResult.Failure(AppError.Validation("Composition kind cannot change", "kind"))
        }
        val revision = CompositionRevision(EFFECTIVE_IMMEDIATELY, command.title, command.placements)
        if (existing == null) {
            owned.add(
                Composition(
                    command.compositionId,
                    command.kind,
                    listOf(revision),
                    goalId = command.goalId,
                    projectId = command.projectId,
                ),
            )
        } else {
            owned[owned.indexOf(existing)] = existing.copy(revisions = existing.revisions + revision)
        }
        return AppResult.Success(revision)
    }

    private companion object {
        val EFFECTIVE_IMMEDIATELY = LocalDate(1970, 1, 1)
    }
}
