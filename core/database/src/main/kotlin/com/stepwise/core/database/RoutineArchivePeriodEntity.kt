package com.stepwise.core.database

import androidx.room.Entity
import androidx.room.ForeignKey
import kotlinx.datetime.LocalDate

@Entity(
    tableName = "routine_archive_periods",
    primaryKeys = ["userId", "compositionId", "archivedFrom"],
    foreignKeys = [
        ForeignKey(
            entity = CompositionEntity::class,
            parentColumns = ["userId", "id"],
            childColumns = ["userId", "compositionId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
)
data class RoutineArchivePeriodEntity(
    val userId: String,
    val compositionId: String,
    val archivedFrom: LocalDate,
    val resumedOn: LocalDate? = null,
)
