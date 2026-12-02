package com.stepwise.core.database

import androidx.room.Dao
import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Upsert
import com.stepwise.core.model.Reminder
import com.stepwise.core.model.ReminderId
import com.stepwise.core.model.ReminderOwnerKind
import com.stepwise.core.model.UserId
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "reminders", indices = [Index("userId"), Index("ownerType", "ownerId")])
data class ReminderEntity(
    @PrimaryKey val id: String,
    val userId: String,
    val ownerType: String,
    val ownerId: String,
    val minutesBefore: Int,
    @Embedded val sync: SyncColumns,
)

fun ReminderEntity.toDomain(): Reminder =
    Reminder(
        id = ReminderId(id),
        userId = UserId(userId),
        ownerType = ReminderOwnerKind.valueOf(ownerType),
        ownerId = ownerId,
        minutesBefore = minutesBefore,
        sync = sync.toDomain(),
    )

fun Reminder.toEntity(): ReminderEntity =
    ReminderEntity(
        id = id.value,
        userId = userId.value,
        ownerType = ownerType.name,
        ownerId = ownerId,
        minutesBefore = minutesBefore,
        sync = sync.toColumns(),
    )

@Dao
interface ReminderDao {
    @Upsert
    suspend fun upsert(reminder: ReminderEntity)

    @Query("SELECT * FROM reminders WHERE userId = :userId")
    fun observeAll(userId: String): Flow<List<ReminderEntity>>

    @Query("SELECT * FROM reminders WHERE id = :id")
    suspend fun getById(id: String): ReminderEntity?
}
