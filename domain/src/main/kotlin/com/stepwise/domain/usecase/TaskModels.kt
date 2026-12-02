package com.stepwise.domain.usecase

import com.stepwise.core.model.GoalId
import com.stepwise.core.model.LifeAreaId
import com.stepwise.core.model.MetricId
import com.stepwise.core.model.ProjectId
import com.stepwise.core.model.ReminderId
import com.stepwise.core.model.TaskId
import com.stepwise.core.model.UserId
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime

data class CreateTaskCommand(
    val userId: UserId,
    val title: String,
    val goalId: GoalId? = null,
    val projectId: ProjectId? = null,
    val lifeAreaId: LifeAreaId? = null,
    val date: LocalDate? = null,
    val time: LocalTime? = null,
    val deadline: LocalDate? = null,
    val durationMinutes: Int? = null,
    val priority: Int? = null,
    val reminderId: ReminderId? = null,
    val metricId: MetricId? = null,
    val plannedResult: Double? = null,
    val goalImpactScore: Int? = null,
)

/**
 * Every field null means "leave unchanged" — the same convention [EditGoalCommand] uses.
 *
 * **[date], [goalId], and [projectId] are the exceptions, each given their own explicit clear
 * path**: `/DATA_MODEL.md` defines Inbox as `date IS NULL`, so "move back to Inbox" is a
 * routine, expected user action - silently making it un-clearable would block a named product
 * flow, not just an edge case. [clearGoal]/[clearProject] exist because
 * `:feature:tasks-inbox`'s own `TaskFormScreen` (DEV-025) is the first form in this codebase to
 * put a selectable "None" chip over this exact field pair - unlike [EditGoalCommand]'s own
 * disclosed-and-accepted `lifeAreaId`/`category` stickiness (where no UI yet visibly promises a
 * working clear), a chip that visibly resets to "None" and then silently keeps the old value on
 * Save is a real, user-facing broken promise, not an acceptable gap (DEV-025 review panel,
 * HIGH - confirmed independently by the logic, design, and user-flow reviewers). `EditGoalCommand`/
 * `EditProjectCommand` have the identical "None" chip over the identical gap for
 * `lifeAreaId`/`projectId`/`goalId` and do NOT yet have this escape hatch - tracked as known,
 * disclosed, not-yet-fixed tech debt in `PROJECT_STATE.md`'s VERIFICATION DEBT (same bug class,
 * different task's own code, deliberately out of this task's scope).
 *
 * **Still-disclosed limitation**: [lifeAreaId]/[deadline]/[metricId]/[goalImpactScore] can be
 * set but never explicitly cleared back to `null` through this command once attached - none of
 * these are a named product state the way Inbox is, and none of them has a picker UI that
 * visibly offers "None" yet, so this remains accepted rather than given a clear-escape-hatch.
 * [priority] is in the same category - `TaskFormScreen`'s priority field has no "None" chip
 * (it's a free-text number field, blank on save means "leave unchanged," not "clear"), the same
 * convention `GoalFormViewModel`'s own priority field already carries.
 *
 * [clearReminder] is a DEV-027 addition, the same `clearGoal`/`clearProject` escape-hatch shape
 * applied to [reminderId] once `TaskFormScreen` gained a reminder picker with a real "None"
 * option - before DEV-027, [reminderId] was itself one of the "still-disclosed limitation" fields
 * above, since no picker UI existed yet to make the gap concretely visible.
 */
data class EditTaskCommand(
    val userId: UserId,
    val taskId: TaskId,
    val title: String? = null,
    val goalId: GoalId? = null,
    val clearGoal: Boolean = false,
    val projectId: ProjectId? = null,
    val clearProject: Boolean = false,
    val lifeAreaId: LifeAreaId? = null,
    val date: LocalDate? = null,
    val clearDate: Boolean = false,
    val time: LocalTime? = null,
    val deadline: LocalDate? = null,
    val durationMinutes: Int? = null,
    val priority: Int? = null,
    val reminderId: ReminderId? = null,
    val clearReminder: Boolean = false,
    val metricId: MetricId? = null,
    val plannedResult: Double? = null,
    val goalImpactScore: Int? = null,
    val archived: Boolean? = null,
)
