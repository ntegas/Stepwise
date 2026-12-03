package com.stepwise.core.database

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Upsert
import com.stepwise.core.model.ActivityId
import com.stepwise.core.model.GoalId
import com.stepwise.core.model.WidgetConfiguration
import com.stepwise.core.model.WidgetQuickAction
import com.stepwise.core.model.WidgetScope

/**
 * [WidgetConfiguration]'s own Room shape (DEV-028) - no `@Embedded` sync columns, unlike every
 * other entity in this database: a widget placement is per-device, never synced
 * (`ARCHITECTURE.md` §19.10). [scope]/[scopeEntityId] mirror [ReminderEntity]'s own
 * discriminator-plus-nullable-id pattern for [WidgetScope]'s four cases rather than four nullable
 * columns, one per case. [enabledQuickActions] is two plain `Boolean` columns, not a serialized
 * set - [WidgetQuickAction] only ever has two values, so a new `Converter` for a one-element-or-
 * two-element set would be more machinery than the two booleans it replaces.
 */
@Entity(tableName = "widget_configurations")
data class WidgetConfigurationEntity(
    @PrimaryKey val appWidgetId: Int,
    val scope: String,
    val scopeEntityId: String?,
    val itemCount: Int,
    val markDoneEnabled: Boolean,
    val startTimerEnabled: Boolean,
)

fun WidgetConfigurationEntity.toDomain(): WidgetConfiguration {
    val resolvedScope =
        when (scope) {
            "TODAY" -> WidgetScope.Today
            "FOCUS_ONLY" -> WidgetScope.FocusOnly
            "ACTIVITY" -> WidgetScope.ForActivity(ActivityId(requireNotNull(scopeEntityId)))
            "GOAL" -> WidgetScope.ForGoal(GoalId(requireNotNull(scopeEntityId)))
            else -> error("Unknown WidgetScope discriminator: $scope")
        }
    val quickActions =
        buildSet {
            if (markDoneEnabled) add(WidgetQuickAction.MARK_DONE)
            if (startTimerEnabled) add(WidgetQuickAction.START_TIMER)
        }
    return WidgetConfiguration(
        appWidgetId = appWidgetId,
        scope = resolvedScope,
        itemCount = itemCount,
        enabledQuickActions = quickActions,
    )
}

fun WidgetConfiguration.toEntity(): WidgetConfigurationEntity {
    val (discriminator, scopeEntityId) =
        when (val resolvedScope = scope) {
            WidgetScope.Today -> "TODAY" to null
            WidgetScope.FocusOnly -> "FOCUS_ONLY" to null
            is WidgetScope.ForActivity -> "ACTIVITY" to resolvedScope.activityId.value
            is WidgetScope.ForGoal -> "GOAL" to resolvedScope.goalId.value
        }
    return WidgetConfigurationEntity(
        appWidgetId = appWidgetId,
        scope = discriminator,
        scopeEntityId = scopeEntityId,
        itemCount = itemCount,
        markDoneEnabled = WidgetQuickAction.MARK_DONE in enabledQuickActions,
        startTimerEnabled = WidgetQuickAction.START_TIMER in enabledQuickActions,
    )
}

@Dao
interface WidgetConfigurationDao {
    @Upsert
    suspend fun upsert(configuration: WidgetConfigurationEntity)

    @Query("SELECT * FROM widget_configurations WHERE appWidgetId = :appWidgetId")
    suspend fun getById(appWidgetId: Int): WidgetConfigurationEntity?

    @Query("DELETE FROM widget_configurations WHERE appWidgetId = :appWidgetId")
    suspend fun delete(appWidgetId: Int)
}
