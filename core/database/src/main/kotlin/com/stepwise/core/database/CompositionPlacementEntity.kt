package com.stepwise.core.database

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import com.stepwise.core.model.ExecutableKind
import com.stepwise.core.model.RecurrencePattern
import com.stepwise.core.model.RoutineTimeTracking
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime

/** A placement carries a schedule snapshot so historical eligibility survives rule edits. */
@Entity(
    tableName = "composition_placements",
    primaryKeys = ["userId", "compositionId", "effectiveOn", "id"],
    foreignKeys = [
        ForeignKey(
            entity = CompositionRevisionEntity::class,
            parentColumns = ["userId", "compositionId", "effectiveOn"],
            childColumns = ["userId", "compositionId", "effectiveOn"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [
        Index(
            value = ["userId", "compositionId", "effectiveOn", "position"],
            name = "index_composition_placement_order",
            unique = true,
        ),
    ],
)
data class CompositionPlacementEntity(
    val userId: String,
    val compositionId: String,
    val effectiveOn: LocalDate,
    val id: String,
    val position: Int,
    val sourceType: ExecutableKind,
    val sourceId: String,
    val recurrenceRuleId: String?,
    val pattern: RecurrencePattern?,
    val startsOn: LocalDate?,
    val endsOn: LocalDate?,
    val time: LocalTime?,
    @ColumnInfo(defaultValue = "'NONE'")
    val timeTracking: RoutineTimeTracking = RoutineTimeTracking.NONE,
    val plannedMinutes: Int? = null,
) {
    init {
        require(position >= 0)
        val validSchedule =
            when {
                pattern != null ->
                    startsOn != null && (endsOn == null || endsOn >= startsOn)
                startsOn != null -> recurrenceRuleId == null && endsOn == null
                else -> recurrenceRuleId == null && endsOn == null && time == null
            }
        require(validSchedule) { "Invalid composition placement schedule" }
        require(timeTracking == RoutineTimeTracking.NONE || sourceType == ExecutableKind.ACTIVITY)
        require(
            if (timeTracking == RoutineTimeTracking.PLANNED) {
                plannedMinutes != null && plannedMinutes > 0
            } else {
                plannedMinutes == null
            },
        ) { "Invalid composition placement duration" }
    }
}
