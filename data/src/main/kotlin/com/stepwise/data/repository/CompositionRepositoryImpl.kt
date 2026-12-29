package com.stepwise.data.repository

import androidx.room.withTransaction
import com.stepwise.core.common.AppError
import com.stepwise.core.common.AppResult
import com.stepwise.core.common.Clock
import com.stepwise.core.common.plusDays
import com.stepwise.core.database.CompositionEntity
import com.stepwise.core.database.CompositionPlacementEntity
import com.stepwise.core.database.CompositionRevisionEntity
import com.stepwise.core.database.RoutineArchivePeriodEntity
import com.stepwise.core.database.StepwiseDatabase
import com.stepwise.core.database.SyncColumns
import com.stepwise.core.model.Composition
import com.stepwise.core.model.CompositionKind
import com.stepwise.core.model.CompositionPlacement
import com.stepwise.core.model.CompositionRevision
import com.stepwise.core.model.CompositionRevisionAtDate
import com.stepwise.core.model.ExecutableKind
import com.stepwise.core.model.GoalId
import com.stepwise.core.model.ProjectId
import com.stepwise.core.model.RecurrenceRuleId
import com.stepwise.core.model.RoutineArchivePeriod
import com.stepwise.core.model.RoutineDayAdjustment
import com.stepwise.core.model.RoutineDayMove
import com.stepwise.core.model.UserId
import com.stepwise.core.model.occurrenceDatesIn
import com.stepwise.data.runCatchingDatabaseCall
import com.stepwise.domain.repository.CompositionRepository
import com.stepwise.domain.repository.SaveCompositionRevisionCommand
import kotlinx.datetime.LocalDate

@Suppress("TooManyFunctions") // Implements the shared composition persistence contract.
class CompositionRepositoryImpl(
    private val database: StepwiseDatabase,
    private val clock: Clock,
) : CompositionRepository {
    override suspend fun getAll(userId: UserId): AppResult<List<Composition>> =
        runCatchingDatabaseCall {
            database.withTransaction {
                val dao = database.compositionExportDao()
                val placements = dao.placementsFor(userId.value).groupBy { it.compositionId to it.effectiveOn }
                val revisions = dao.revisionsFor(userId.value).groupBy { it.compositionId }
                val periods = database.compositionDao().archivePeriods(userId.value).groupBy { it.compositionId }
                dao.compositionsFor(userId.value).map { composition ->
                    composition.toDomain(
                        revisions[composition.id].orEmpty(),
                        placements,
                        periods[composition.id].orEmpty(),
                    )
                }
            }
        }

    override suspend fun getRoutineIds(userId: UserId): AppResult<List<String>> =
        idsForKind(userId, CompositionKind.ROUTINE)

    override suspend fun getProgrammeIds(userId: UserId): AppResult<List<String>> =
        idsForKind(userId, CompositionKind.PROGRAMME)

    private suspend fun idsForKind(
        userId: UserId,
        kind: CompositionKind,
    ): AppResult<List<String>> =
        runCatchingDatabaseCall { database.compositionDao().idsForKind(userId.value, kind.name) }

    override suspend fun getRevisionAtDate(
        userId: UserId,
        compositionId: String,
        date: LocalDate,
    ): AppResult<CompositionRevisionAtDate?> =
        runCatchingDatabaseCall {
            database.withTransaction {
                val dao = database.compositionDao()
                val ownerId = userId.value
                val composition = dao.compositionFor(ownerId, compositionId) ?: return@withTransaction null
                val revision = dao.revisionFor(ownerId, compositionId, date) ?: return@withTransaction null
                val placements = dao.placementsFor(ownerId, compositionId, revision.effectiveOn)
                CompositionRevisionAtDate(compositionId, composition.kind, revision.toDomain(placements))
            }
        }

    override suspend fun setRoutineArchived(
        userId: UserId,
        routineId: String,
        archived: Boolean,
        today: LocalDate,
    ): AppResult<Unit> =
        runCatchingDatabaseCall {
            database.withTransaction {
                val dao = database.compositionDao()
                val owner = userId.value
                val routine = dao.compositionFor(owner, routineId)?.takeIf { it.kind == CompositionKind.ROUTINE }
                when {
                    routine == null -> AppResult.Failure(AppError.Auth("Routine unavailable"))
                    routine.archived == archived -> AppResult.Success(Unit)
                    else -> {
                        dao.setRoutineArchived(owner, routineId, archived)
                        if (archived) {
                            dao.openArchivePeriod(RoutineArchivePeriodEntity(owner, routineId, today.plusDays(1)))
                        } else {
                            dao.closeArchivePeriod(owner, routineId, today)
                        }
                        AppResult.Success(Unit)
                    }
                }
            }
        }.andThen { it }

    override suspend fun routineDayAdjustment(
        userId: UserId,
        routineId: String,
        date: LocalDate,
    ): AppResult<RoutineDayAdjustment> =
        runCatchingDatabaseCall {
            val moves = database.compositionDao().movesAtDate(userId.value, routineId, date)
            RoutineDayAdjustment(
                outgoing = moves.singleOrNull { it.fromDate == date }?.toDomain(),
                incoming = moves.singleOrNull { it.toDate == date }?.toDomain(),
                archivedOnDate = database.compositionDao().isArchivedOn(userId.value, routineId, date),
            )
        }

    override suspend fun routineDayMoves(userId: UserId): AppResult<List<RoutineDayMove>> =
        runCatchingDatabaseCall { database.compositionDao().movesFor(userId.value).map { it.toDomain() } }

    override suspend fun saveRoutineDayMoves(
        userId: UserId,
        moves: List<RoutineDayMove>,
        restored: Set<RoutineDayMove>,
    ): AppResult<Unit> =
        runCatchingDatabaseCall {
            database.withTransaction {
                val dao = database.compositionDao()
                moves.forEach { dao.removeMove(userId.value, it.routineId, it.from) }
                dao.insertMoves(moves.filterNot { it in restored }.map { it.toEntity(userId) })
            }
        }

    override suspend fun saveNextRevision(command: SaveCompositionRevisionCommand): AppResult<CompositionRevision> =
        runCatchingDatabaseCall {
            database.withTransaction {
                val dao = database.compositionDao()
                val ownerId = command.userId.value
                val compositionId = command.compositionId
                val placements = command.placements
                val existing = dao.compositionFor(ownerId, compositionId)
                val unavailable = placements.any { !isOwnedPlacement(command.userId, it) }
                val today = clock.todayIn(command.timeZone)
                val initialToday =
                    existing == null &&
                        command.kind == CompositionKind.ROUTINE &&
                        placements.any { it.startsToday(today) }
                val effectiveOn = if (initialToday) today else today.plusDays(1)
                val changedDate = command.expectedEffectiveOn?.let { it != effectiveOn } == true
                val future = command.replaceFutureRevisionOn
                when {
                    changedDate -> AppResult.Failure(AppError.Validation("Routine date changed", "effectiveOn"))
                    unavailable -> AppResult.Failure(AppError.Auth("Composition placement is unavailable"))
                    !canReplaceFuture(dao, command, effectiveOn, future) ->
                        AppResult.Failure(AppError.Validation("The future routine was changed", "effectiveOn"))
                    existing != null && existing.kind != command.kind ->
                        AppResult.Failure(AppError.Validation("Composition kind cannot change", "kind"))
                    else -> {
                        val title = command.title
                        val revision = CompositionRevisionEntity(ownerId, compositionId, effectiveOn, title)
                        val rows = placements.mapIndexed { index, placement -> placement.toEntity(revision, index) }
                        val identity =
                            CompositionEntity(
                                ownerId,
                                compositionId,
                                command.kind,
                                goalId = command.goalId?.value,
                                projectId = command.projectId?.value,
                            )
                        if (initialToday) {
                            dao.savePendingRevision(today, revision, rows, startingRoutine = identity)
                        } else {
                            if (existing == null) dao.insertComposition(identity)
                            if (future != null) dao.removeFutureRevision(ownerId, compositionId, future)
                            dao.savePendingRevision(today, revision, rows)
                        }
                        AppResult.Success(CompositionRevision(revision.effectiveOn, title, placements))
                    }
                }
            }
        }.andThen { it }

    private suspend fun canReplaceFuture(
        dao: com.stepwise.core.database.CompositionDao,
        command: SaveCompositionRevisionCommand,
        effectiveOn: LocalDate,
        future: LocalDate?,
    ): Boolean {
        if (future == null) return true
        val owner = command.userId.value
        val id = command.compositionId
        return command.kind == CompositionKind.ROUTINE &&
            future > effectiveOn &&
            dao.revisionFor(owner, id, effectiveOn) == null &&
            dao.revisionFor(owner, id, future)?.effectiveOn == future
    }

    private suspend fun isOwnedPlacement(
        userId: UserId,
        placement: CompositionPlacement,
    ): Boolean {
        val sourceId = placement.sourceId
        val sourceOwner =
            when (placement.sourceType) {
                ExecutableKind.TASK ->
                    database.taskDao().getById(sourceId)?.let { liveOwner(it.userId, it.sync) }
                ExecutableKind.ACTIVITY ->
                    database.activityDao().getById(sourceId)?.let { liveOwner(it.userId, it.sync) }
                ExecutableKind.HABIT ->
                    database.habitDao().getById(sourceId)?.let { liveOwner(it.userId, it.sync) }
            }
        val ruleId = placement.ruleId
        return sourceOwner == userId.value && (ruleId == null || ruleMatches(userId, placement, ruleId))
    }

    private suspend fun ruleMatches(
        userId: UserId,
        placement: CompositionPlacement,
        ruleId: RecurrenceRuleId,
    ): Boolean {
        val rule = database.recurrenceRuleDao().getById(ruleId.value) ?: return false
        val owned = rule.userId == userId.value && rule.sync.deletedAt == null
        val sameSource = rule.ownerType == placement.sourceType && rule.ownerId == placement.sourceId
        val sameDates = rule.startsOn == placement.startsOn && rule.endsOn == placement.endsOn
        val sameSchedule = rule.pattern == placement.pattern && rule.time == placement.time
        return owned && sameSource && sameDates && sameSchedule
    }
}

private fun CompositionPlacement.startsToday(today: LocalDate): Boolean =
    startsOn == today &&
        ruleId == null &&
        (pattern?.occurrenceDatesIn(today, endsOn, today..today)?.isNotEmpty() ?: true)

private fun liveOwner(
    userId: String,
    sync: SyncColumns,
): String? = userId.takeIf { sync.deletedAt == null }

private fun CompositionEntity.toDomain(
    revisions: List<CompositionRevisionEntity>,
    placements: Map<Pair<String, LocalDate>, List<CompositionPlacementEntity>>,
    archivePeriods: List<RoutineArchivePeriodEntity>,
): Composition =
    Composition(
        id,
        kind,
        revisions.map { revision ->
            val entries = placements[id to revision.effectiveOn].orEmpty()
            revision.toDomain(entries)
        },
        archived,
        archivePeriods.map { RoutineArchivePeriod(it.archivedFrom, it.resumedOn) },
        goalId?.let(::GoalId),
        projectId?.let(::ProjectId),
    )

private fun CompositionRevisionEntity.toDomain(placements: List<CompositionPlacementEntity>): CompositionRevision =
    CompositionRevision(effectiveOn, title, placements.map { it.toDomain() })

private fun CompositionPlacementEntity.toDomain(): CompositionPlacement =
    CompositionPlacement(
        id,
        sourceType,
        sourceId,
        recurrenceRuleId?.let(::RecurrenceRuleId),
        pattern,
        startsOn,
        endsOn,
        time,
        timeTracking,
        plannedMinutes,
    )

private fun CompositionPlacement.toEntity(
    revision: CompositionRevisionEntity,
    position: Int,
): CompositionPlacementEntity =
    CompositionPlacementEntity(
        userId = revision.userId,
        compositionId = revision.compositionId,
        effectiveOn = revision.effectiveOn,
        id = id,
        position = position,
        sourceType = sourceType,
        sourceId = sourceId,
        recurrenceRuleId = ruleId?.value,
        pattern = pattern,
        startsOn = startsOn,
        endsOn = endsOn,
        time = time,
        timeTracking = timeTracking,
        plannedMinutes = plannedMinutes,
    )
