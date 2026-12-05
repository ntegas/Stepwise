package com.stepwise.core.database

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Upsert
import kotlinx.datetime.LocalDate

@Dao
abstract class CompositionDao {
    @Query("SELECT id FROM compositions WHERE userId = :userId AND kind = :kind ORDER BY id")
    abstract suspend fun idsForKind(
        userId: String,
        kind: String,
    ): List<String>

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

    @Transaction
    open suspend fun savePendingRevision(
        today: LocalDate,
        revision: CompositionRevisionEntity,
        placements: List<CompositionPlacementEntity>,
    ) {
        require(revision.effectiveOn.toEpochDays() == today.toEpochDays() + 1)
        require(
            placements.all {
                it.userId == revision.userId &&
                    it.compositionId == revision.compositionId &&
                    it.effectiveOn == revision.effectiveOn
            },
        )
        upsertRevision(revision)
        deletePlacements(revision.userId, revision.compositionId, revision.effectiveOn)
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
