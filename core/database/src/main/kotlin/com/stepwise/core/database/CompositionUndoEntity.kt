package com.stepwise.core.database

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.Query

@Entity(
    tableName = "composition_undo",
    primaryKeys = ["userId", "batchId", "sessionId"],
    indices = [
        Index(value = ["userId", "sessionId"]),
        Index(value = ["occurrenceId"]),
    ],
)
data class CompositionUndoEntity(
    val userId: String,
    val batchId: String,
    val sessionId: String,
    val occurrenceId: String?,
    val occurrenceExisted: Boolean,
    val invalidated: Boolean,
    val undone: Boolean = false,
)

@Dao
interface CompositionUndoDao {
    @Insert
    suspend fun insert(entries: List<CompositionUndoEntity>)

    @Query(
        "SELECT * FROM composition_undo " +
            "WHERE userId = :userId AND batchId = :batchId AND undone = 0 ORDER BY sessionId",
    )
    suspend fun entries(
        userId: String,
        batchId: String,
    ): List<CompositionUndoEntity>

    @Query(
        "SELECT EXISTS(SELECT 1 FROM composition_undo " +
            "WHERE userId = :userId AND sessionId = :sessionId AND undone = 1 AND invalidated = 0)",
    )
    suspend fun wasUndone(
        userId: String,
        sessionId: String,
    ): Boolean

    @Query(
        "UPDATE composition_undo SET undone = 1, invalidated = 0 " +
            "WHERE userId = :userId AND batchId = :batchId AND sessionId = :sessionId",
    )
    suspend fun consume(
        userId: String,
        batchId: String,
        sessionId: String,
    )

    @Query("UPDATE composition_undo SET invalidated = 1 WHERE userId = :userId AND sessionId = :sessionId")
    suspend fun invalidateSession(
        userId: String,
        sessionId: String,
    )

    @Query("UPDATE composition_undo SET invalidated = 1 WHERE occurrenceId = :occurrenceId")
    suspend fun invalidateOccurrence(occurrenceId: String)
}
