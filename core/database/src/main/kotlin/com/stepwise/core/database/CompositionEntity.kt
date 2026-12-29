package com.stepwise.core.database

import androidx.room.ColumnInfo
import androidx.room.Entity
import com.stepwise.core.model.CompositionKind

/** Local canonical identity for a routine or programme, scoped to its owner. */
@Entity(tableName = "compositions", primaryKeys = ["userId", "id"])
data class CompositionEntity(
    val userId: String,
    val id: String,
    val kind: CompositionKind,
    @ColumnInfo(defaultValue = "0") val archived: Boolean = false,
)
