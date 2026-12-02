package com.stepwise.domain.usecase

import com.stepwise.core.model.ActivityId
import com.stepwise.core.model.HabitId
import com.stepwise.core.model.MetricId
import com.stepwise.core.model.ReminderId
import com.stepwise.core.model.UserId

data class CreateHabitCommand(
    val userId: UserId,
    val title: String,
    val targetValue: Double,
    val metricId: MetricId,
    val activityId: ActivityId? = null,
    val reminderId: ReminderId? = null,
)

/**
 * Every field null means "leave unchanged" — the same convention [EditGoalCommand] uses.
 *
 * [clearReminder] exists for the same reason [EditTaskCommand.clearGoal]/[EditTaskCommand.clearProject]
 * do (DEV-025 review, HIGH): DEV-027's own `HabitFormScreen` reminder picker is the first UI to put a
 * removable reminder control over this field, so "set it, then remove it" must not silently no-op.
 */
data class EditHabitCommand(
    val userId: UserId,
    val habitId: HabitId,
    val title: String? = null,
    val targetValue: Double? = null,
    val metricId: MetricId? = null,
    val activityId: ActivityId? = null,
    val reminderId: ReminderId? = null,
    val clearReminder: Boolean = false,
    val archived: Boolean? = null,
)
