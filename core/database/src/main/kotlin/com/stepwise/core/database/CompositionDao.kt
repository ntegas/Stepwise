package com.stepwise.core.database

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Upsert
import com.stepwise.core.model.CompositionKind
import kotlinx.datetime.LocalDate

@Dao
@Suppress("TooManyFunctions") // All routes share this Room API for identities, revisions and dated moves.
abstract class CompositionDao {
    @Query("SELECT id FROM compositions WHERE userId = :userId AND kind = :kind AND archived = 0 ORDER BY id")
    abstract suspend fun idsForKind(
        userId: String,
        kind: String,
    ): List<String>

    @Query("UPDATE compositions SET archived = :archived WHERE userId = :owner AND id = :id AND kind = 'ROUTINE'")
    abstract suspend fun setRoutineArchived(
        owner: String,
        id: String,
        archived: Boolean,
    ): Int

    @Query(
        """
        SELECT * FROM routine_day_moves
        WHERE userId = :owner AND compositionId = :id AND (fromDate = :date OR toDate = :date)
        """,
    )
    abstract suspend fun movesAtDate(
        owner: String,
        id: String,
        date: LocalDate,
    ): List<RoutineDayMoveEntity>

    @Query("SELECT * FROM routine_day_moves WHERE userId = :owner")
    abstract suspend fun movesFor(owner: String): List<RoutineDayMoveEntity>

    @Query(
        """
        SELECT EXISTS(SELECT 1 FROM routine_archive_periods
        WHERE userId = :owner AND compositionId = :id AND archivedFrom <= :date
            AND (resumedOn IS NULL OR :date < resumedOn))
        """,
    )
    abstract suspend fun isArchivedOn(
        owner: String,
        id: String,
        date: LocalDate,
    ): Boolean

    @Query("SELECT * FROM routine_archive_periods WHERE userId = :owner ORDER BY archivedFrom")
    abstract suspend fun archivePeriods(owner: String): List<RoutineArchivePeriodEntity>

    @Upsert
    abstract suspend fun openArchivePeriod(period: RoutineArchivePeriodEntity)

    @Query(
        """
        UPDATE routine_archive_periods
        SET resumedOn = MAX(archivedFrom, :today)
        WHERE userId = :owner AND compositionId = :id AND resumedOn IS NULL
        """,
    )
    abstract suspend fun closeArchivePeriod(
        owner: String,
        id: String,
        today: LocalDate,
    )

    @Query("DELETE FROM routine_day_moves WHERE userId = :owner AND compositionId = :id AND fromDate = :from")
    abstract suspend fun removeMove(
        owner: String,
        id: String,
        from: LocalDate,
    )

    @Insert
    abstract suspend fun insertMoves(moves: List<RoutineDayMoveEntity>)

    @Insert
    abstract suspend fun insertComposition(composition: CompositionEntity)

    @Query("SELECT * FROM compositions WHERE userId = :userId AND id = :id")
    abstract suspend fun compositionFor(
        userId: String,
        id: String,
    ): CompositionEntity?

    @Query(
        """
        SELECT * FROM composition_revisions
        WHERE userId = :userId AND compositionId = :compositionId AND effectiveOn <= :date
        ORDER BY effectiveOn DESC LIMIT 1
        """,
    )
    abstract suspend fun revisionFor(
        userId: String,
        compositionId: String,
        date: LocalDate,
    ): CompositionRevisionEntity?

    @Query(
        """
        SELECT * FROM composition_placements
        WHERE userId = :userId AND compositionId = :compositionId AND effectiveOn = :effectiveOn
        ORDER BY position
        """,
    )
    abstract suspend fun placementsFor(
        userId: String,
        compositionId: String,
        effectiveOn: LocalDate,
    ): List<CompositionPlacementEntity>

    @Query(
        """
        DELETE FROM composition_revisions
        WHERE userId = :owner AND compositionId = :id AND effectiveOn = :effectiveOn
        """,
    )
    abstract suspend fun removeFutureRevision(
        owner: String,
        id: String,
        effectiveOn: LocalDate,
    ): Int

    @Insert
    protected abstract suspend fun insertRevision(revision: CompositionRevisionEntity)

    @Transaction
    open suspend fun savePendingRevision(
        today: LocalDate,
        revision: CompositionRevisionEntity,
        placements: List<CompositionPlacementEntity>,
        startingRoutine: CompositionEntity? = null,
    ) {
        require(
            placements.all {
                it.userId == revision.userId &&
                    it.compositionId == revision.compositionId &&
                    it.effectiveOn == revision.effectiveOn
            },
        )
        if (startingRoutine == null) {
            require(revision.effectiveOn.toEpochDays() == today.toEpochDays() + 1)
            upsertRevision(revision)
            deletePlacements(revision.userId, revision.compositionId, revision.effectiveOn)
        } else {
            // Both inserts abort on conflict. Never replace a recorded day via this path.
            require(startingRoutine.kind == CompositionKind.ROUTINE && revision.effectiveOn == today)
            require(revision.userId == startingRoutine.userId && revision.compositionId == startingRoutine.id)
            require(placements.any { it.startsOn == today })
            insertComposition(startingRoutine)
            insertRevision(revision)
        }
        insertPlacements(placements)
    }

    @Upsert
    protected abstract suspend fun upsertRevision(revision: CompositionRevisionEntity)

    @Query(
        """
        DELETE FROM composition_placements
        WHERE userId = :userId AND compositionId = :compositionId AND effectiveOn = :effectiveOn
        """,
    )
    protected abstract suspend fun deletePlacements(
        userId: String,
        compositionId: String,
        effectiveOn: LocalDate,
    )

    @Insert
    protected abstract suspend fun insertPlacements(placements: List<CompositionPlacementEntity>)
}
