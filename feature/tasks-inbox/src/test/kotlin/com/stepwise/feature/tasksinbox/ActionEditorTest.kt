package com.stepwise.feature.tasksinbox

import com.stepwise.core.model.GoalId
import com.stepwise.core.model.ProjectId
import com.stepwise.core.model.TaskId
import com.stepwise.core.model.TaskStep
import kotlinx.datetime.DayOfWeek
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class ActionEditorTest {
    private val draft = TaskFormUiState(title = "Morning routine")

    @Test
    fun datedStepsCanEnterWeekdayEditorWithoutLosingTheirSchedule() {
        val workout =
            draft.copy(
                date = "2027-01-04",
                time = "07:30",
                steps = listOf(TaskStep("1", "Stretch"), TaskStep("2", "Walk")),
                repeatDays = setOf(DayOfWeek.MONDAY, DayOfWeek.WEDNESDAY),
            )
        assertTrue(workout.canStartStepSchedule())
        assertFalse(workout.canChooseTracking())
        assertFalse(workout.copy(steps = listOf(TaskStep("1", " "))).canStartStepSchedule())
        assertFalse(workout.copy(steps = listOf(TaskStep("1", "Walk", true))).canStartStepSchedule())
    }

    @Test
    fun specializedSaveCannotDropAnExistingActionOrItsOptions() {
        assertTrue(draft.canChooseTracking())
        for (
        locked in
        listOf(
            draft.copy(goalId = GoalId("goal")),
            draft.copy(projectId = ProjectId("list")),
            draft.copy(priority = "2"),
            draft.copy(reminderMinutesBefore = 0),
            draft.copy(mode = TaskFormMode.Edit(TaskId("task"))),
            draft.copy(isSubmitting = true),
            draft.copy(saved = true),
        )
        ) {
            assertFalse(locked.canChooseTracking())
        }
    }

    // NAVIGATION_FIX_PROMPTS.md Block 2: unlike canChooseTracking, canStartStepSchedule no
    // longer blocks on a chosen goal/list - RoutineEditorViewModel now has somewhere to put
    // them (see TaskWeekdaysPicker.kt's own KDoc on hasUnsupportedRoutineOptions).
    @Test
    fun aChosenGoalOrListNoLongerBlocksCreatingARoutineFromSteps() {
        assertTrue(draft.copy(goalId = GoalId("goal")).canStartStepSchedule())
        assertTrue(draft.copy(projectId = ProjectId("list")).canStartStepSchedule())
    }

    @Test
    fun reminderOrPriorityStillBlocksCreatingARoutineFromSteps() {
        assertFalse(draft.copy(priority = "2").canStartStepSchedule())
        assertFalse(draft.copy(reminderMinutesBefore = 0).canStartStepSchedule())
    }

    @Test
    fun otherLockedStatesStillBlockCreatingARoutineFromSteps() {
        assertFalse(draft.copy(mode = TaskFormMode.Edit(TaskId("task"))).canStartStepSchedule())
        assertFalse(draft.copy(isSubmitting = true).canStartStepSchedule())
        assertFalse(draft.copy(saved = true).canStartStepSchedule())
    }
}
