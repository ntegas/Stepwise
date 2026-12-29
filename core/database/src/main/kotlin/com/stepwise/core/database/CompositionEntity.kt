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
    // NAVIGATION_FIX_PROMPTS.md Block 2: set only at creation, a display-only Goal/List shortcut
    // - see Composition.goalId's own KDoc. Never written again by a later revision save.
    @ColumnInfo(defaultValue = "NULL") val goalId: String? = null,
    @ColumnInfo(defaultValue = "NULL") val projectId: String? = null,
)
