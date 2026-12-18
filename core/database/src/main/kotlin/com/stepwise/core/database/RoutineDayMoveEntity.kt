package com.stepwise.core.database

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import kotlinx.datetime.LocalDate

@Entity(
    tableName = "routine_day_moves",
    primaryKeys = ["userId", "compositionId", "fromDate"],
    foreignKeys = [
        ForeignKey(
            entity = CompositionEntity::class,
            parentColumns = ["userId", "id"],
            childColumns = ["userId", "compositionId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [
        Index(value = ["userId", "compositionId", "toDate"], unique = true),
    ],
)
data class RoutineDayMoveEntity(
    val userId: String,
    val compositionId: String,
    val fromDate: LocalDate,
    val toDate: LocalDate,
    val title: String,
    val stepsJson: String,
)
