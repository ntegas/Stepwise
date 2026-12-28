package com.stepwise.core.database

import androidx.room.Entity
import androidx.room.ForeignKey
import kotlinx.datetime.LocalDate

/** The composition title and placement set effective from a fixed calendar date. */
@Entity(
    tableName = "composition_revisions",
    primaryKeys = ["userId", "compositionId", "effectiveOn"],
    foreignKeys = [
        ForeignKey(
            entity = CompositionEntity::class,
            parentColumns = ["userId", "id"],
            childColumns = ["userId", "compositionId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
)
data class CompositionRevisionEntity(
    val userId: String,
    val compositionId: String,
    val effectiveOn: LocalDate,
    val title: String,
)
