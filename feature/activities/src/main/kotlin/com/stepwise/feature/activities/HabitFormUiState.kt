package com.stepwise.feature.activities

import com.stepwise.core.model.Activity
import com.stepwise.core.model.ActivityId
import com.stepwise.core.model.Habit
import com.stepwise.core.model.HabitId
import com.stepwise.core.model.Metric
import com.stepwise.core.model.MetricId

/** Create vs. Edit - [Edit.habitId] is the only thing distinguishing the two beyond pre-filled fields. */
sealed interface HabitFormMode {
    data object Create : HabitFormMode

    data class Edit(
        val habitId: HabitId,
    ) : HabitFormMode
}

/**
 * Whether a new Habit tracks a real measurement or is just a fact-only "did it or not" check
 * (FIX-10-15 #6, owner-confirmed 2026-12-16: creation always forced a Metric + numeric target,
 * even for habits like "floss teeth" that never needed either). Create mode only, mirroring
 * [com.stepwise.feature.goals.GoalTrackingChoice]'s own precedent exactly - [HabitFormViewModel]
 * never redefines an existing Habit's tracking shape on Edit, so this choice has nothing to drive
 * there; [HabitFormViewModel.save] on [SIMPLE] resolves the catalog's `"count"` [Metric] by key
 * (never a hardcoded id - [Metric] is a shared, unowned catalog, `Metric.kt`'s own KDoc) and a
 * fixed target of 1 - zero schema change, reusing [Habit.metricId]/[Habit.targetValue] exactly as
 * FIX-08 reused [com.stepwise.core.model.GoalProgressMode.MANUAL] for the same "no migration, no
 * new enum value" reason.
 */
enum class HabitTrackingChoice {
    SIMPLE,
    MEASURABLE,
}

/**
 * `:feature:activities`'s own Create/Edit Habit form state (`/ROADMAP.md` DEV-018) - the same
 * shape `GoalFormUiState`/`ActivityFormUiState` established, narrowed to [Habit]'s own field set
 * (title, targetValue, metricId, an optional [activityId] - `/core/model/.../Activity.kt`'s own
 * KDoc: "a Habit need not be tied to a pre-existing Activity").
 */
data class HabitFormUiState(
    val mode: HabitFormMode = HabitFormMode.Create,
    val title: String = "",
    val trackingChoice: HabitTrackingChoice = HabitTrackingChoice.SIMPLE,
    val targetValue: String = "",
    val metricId: MetricId? = null,
    val activityId: ActivityId? = null,
    val metrics: List<Metric> = emptyList(),
    val activities: List<Activity> = emptyList(),
    val titleError: Boolean = false,
    val targetValueError: Boolean = false,
    val metricError: Boolean = false,
    val isSubmitting: Boolean = false,
    val hasError: Boolean = false,
    val saved: Boolean = false,
)

internal fun HabitFormUiState.copyFrom(habit: Habit): HabitFormUiState =
    copy(
        title = habit.title,
        targetValue = habit.targetValue.toString(),
        metricId = habit.metricId,
        activityId = habit.activityId,
    )
