package com.stepwise.feature.tasksinbox

import com.stepwise.core.model.Goal
import com.stepwise.core.model.GoalId
import com.stepwise.core.model.Project
import com.stepwise.core.model.ProjectId
import com.stepwise.core.model.ReminderId
import com.stepwise.core.model.Task
import com.stepwise.core.model.TaskId
import com.stepwise.core.model.TaskStep
import kotlinx.datetime.DayOfWeek

/** Create vs. Edit — [Edit.taskId] is the only thing distinguishing the two beyond pre-filled fields. */
sealed interface TaskFormMode {
    data object Create : TaskFormMode

    data class Edit(
        val taskId: TaskId,
    ) : TaskFormMode
}

/**
 * `:feature:tasks-inbox`'s own Create/Edit Task form state — the same shape
 * [ProjectFormUiState][com.stepwise.feature.goals.ProjectFormUiState] already established:
 * field-level `*Error` flags drive inline validation, [hasError] is a save-time failure resolved
 * to a fixed localized string by the screen, [goals]/[projects] back the optional attachment
 * pickers. [date] is a plain ISO-text field, parsed on [save] - **unlike**
 * [GoalFormUiState][com.stepwise.feature.goals.GoalFormUiState]'s own `deadline` field, which
 * already pairs its text fallback with a real `DatePickerDialog` (DEV-016 HIGH user-flow fix),
 * this field has no picker yet - a real, disclosed gap for this task specifically, not inherited
 * from Goal's (already-closed) one; a future pass should copy `GoalFormScreen`'s own
 * `DeadlineField` shape here. Deliberately narrower than [Task]'s full field set
 * (`/PRODUCT_CANON.md` §38
 * Progressive Disclosure) - no `lifeAreaId`/`deadline`/`durationMinutes`/`metricId`/
 * `plannedResult`/`goalImpactScore` picker exists yet, the same "basic fields now,
 * advanced fields once a real consumer needs them" disclosed gap `GoalFormScreen`'s own metric
 * picker already states. A blank [date] is a deliberate, named state, not an omission -
 * clearing it (`/DATA_MODEL.md`'s Inbox = `date IS NULL`) is `EditTaskCommand.clearDate`'s own
 * explicit escape hatch.
 *
 * [time]/[reminderMinutesBefore] are DEV-027 additions. [time] is the same plain-ISO-text
 * convention as [date] (`"14:30"`) - this form had no way to set [Task.time] at all before this,
 * which [reminderMinutesBefore] needs as its anchor (`ADR-019`): a Reminder cannot be set until
 * [time] holds a real value, per that ADR's own "no invented default hour" rule.
 * [reminderId]/[reminderOwnerType] track the already-persisted [com.stepwise.core.model.Reminder]
 * row (if any) while editing - [reminderMinutesBefore] alone is the user-facing picker value;
 * [TaskFormViewModel.saveTask] diffs the two to decide whether to create, update, or cancel a
 * Reminder on save, never a third write path of its own.
 */
data class TaskFormUiState(
    val mode: TaskFormMode = TaskFormMode.Create,
    val title: String = "",
    val date: String = "",
    val time: String = "",
    val goalId: GoalId? = null,
    val projectId: ProjectId? = null,
    val priority: String = "",
    val archived: Boolean = false,
    val reminderId: ReminderId? = null,
    val reminderMinutesBefore: Int? = null,
    val goals: List<Goal> = emptyList(),
    val projects: List<Project> = emptyList(),
    val titleError: Boolean = false,
    val dateError: Boolean = false,
    val timeError: Boolean = false,
    val priorityError: Boolean = false,
    val isSubmitting: Boolean = false,
    val hasError: Boolean = false,
    val saved: Boolean = false,
    val savedWithoutDate: Boolean = false,
    val steps: List<TaskStep> = emptyList(),
    val showStepErrors: Boolean = false,
    val canCheckSteps: Boolean = false,
    val stepsLocked: Boolean = false,
    val checklistDay: String? = null,
    val repeatDays: Set<DayOfWeek> = emptySet(),
    val hasRepeatRule: Boolean = false,
    val canEditRepeat: Boolean = true,
    val repeatError: Boolean = false,
    val stepTemplates: List<TaskStep> = emptyList(),
    val stepWeekdays: Map<String, Set<DayOfWeek>>? = null,
    val canSetStepWeekdays: Boolean = false,
)

internal fun TaskFormUiState.copyFrom(task: Task): TaskFormUiState =
    copy(
        title = task.title,
        date = task.date?.toString().orEmpty(),
        time = task.time?.toString().orEmpty(),
        goalId = task.goalId,
        projectId = task.projectId,
        priority = task.priority?.toString().orEmpty(),
        archived = task.archived,
        reminderId = task.reminderId,
        steps = task.steps,
        canCheckSteps = task.steps.isNotEmpty(),
        stepsLocked = task.checklistCompletedOn != null,
    )
