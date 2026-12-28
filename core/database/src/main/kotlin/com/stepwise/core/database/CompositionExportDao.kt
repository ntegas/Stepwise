package com.stepwise.core.database

import androidx.room.Dao
import androidx.room.Query

@Dao
interface CompositionExportDao {
    @Query("SELECT * FROM compositions WHERE userId = :userId ORDER BY id")
    suspend fun compositionsFor(userId: String): List<CompositionEntity>

    @Query("SELECT * FROM composition_revisions WHERE userId = :userId ORDER BY compositionId, effectiveOn")
    suspend fun revisionsFor(userId: String): List<CompositionRevisionEntity>

    @Query("SELECT * FROM composition_placements WHERE userId = :userId ORDER BY compositionId, effectiveOn, position")
    suspend fun placementsFor(userId: String): List<CompositionPlacementEntity>
}
