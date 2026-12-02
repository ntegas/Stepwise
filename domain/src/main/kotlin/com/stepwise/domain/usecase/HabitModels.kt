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
 * do (DEV-025 review, HIGH): a "set it, then remove it" escape hatch must never silently no-op,
 * even though no UI actually exercises this field yet - `HabitFormScreen` has no reminder picker
 * at all as of DEV-027 (disclosed VERIFICATION DEBT: Habit Form has no recurrence-schedule-
 * creation UI at all, a separate pre-existing gap a reminder picker would have nothing to anchor
 * to). [reminderId]/[clearReminder] exist now for the same reason `Habit.reminderId` itself
 * does - `/DATA_MODEL.md`'s own `reminders.owner_type (task|habit)` sketch, proven end-to-end by
 * the identical Task-side wiring - not because any screen calls them today.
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
