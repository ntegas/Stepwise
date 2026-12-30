package com.stepwise.data

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Transaction
import androidx.room.Upsert

/** One record of the person's data as JSON. ADR-001 explains why there is one table and not ten. */
@Entity(tableName = "record", primaryKeys = ["type", "id"])
internal data class RecordRow(
    val type: String,
    val id: String,
    val body: String,
)

@Dao
internal interface RecordDao {
    @Query("SELECT * FROM record")
    suspend fun all(): List<RecordRow>

    @Upsert
    suspend fun put(rows: List<RecordRow>)

    @Query("DELETE FROM record WHERE type = :type AND id = :id")
    suspend fun drop(
        type: String,
        id: String,
    )

    /** All of it or nothing, so a phone switched off in between never leaves half an answer. */
    @Transaction
    suspend fun write(
        rows: List<RecordRow>,
        gone: List<Pair<String, String>>,
    ) {
        gone.forEach { (type, id) -> drop(type, id) }
        put(rows)
    }
}

@Database(entities = [RecordRow::class], version = 1)
internal abstract class StepwiseDb : RoomDatabase() {
    abstract fun records(): RecordDao

    companion object {
        /** A new name: the database of the app before the redesign is not read and not touched. */
        private const val NAME = "stepwise2.db"

        fun open(context: Context): StepwiseDb =
            Room.databaseBuilder(context.applicationContext, StepwiseDb::class.java, NAME).build()
    }
}
