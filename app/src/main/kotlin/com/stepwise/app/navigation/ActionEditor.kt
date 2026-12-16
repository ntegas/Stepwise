package com.stepwise.app.navigation

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import com.stepwise.app.R
import com.stepwise.core.designsystem.component.StepwiseTextButton
import com.stepwise.feature.activities.ActivityActionFields
import com.stepwise.feature.activities.ActivityFormViewModel
import com.stepwise.feature.activities.HabitActionFields
import com.stepwise.feature.activities.HabitFormViewModel
import com.stepwise.feature.goals.ProjectActionFields
import com.stepwise.feature.goals.ProjectFormViewModel
import com.stepwise.feature.tasksinbox.ActionEditorExtensions

internal const val ARG_OPTION = "actionOption"

internal enum class ActionOption(
    val label: Int,
) {
    NONE(R.string.action_plain),
    TIMER(R.string.action_measure_time),
    REGULARITY(R.string.action_track_habit),
    LIST(R.string.action_independent_list),
}

internal fun actionRoute(option: ActionOption): String = "$ROUTE_TASK_CREATE?$ARG_OPTION=${option.name}"

// One navigation entry owns the title and all optional editors. Switching back does not save
// or create anything. Each specialized ViewModel is scoped to this entry and created on demand.
@Composable
internal fun actionExtensions(
    initial: String?,
    nav: NavHostController,
): ActionEditorExtensions {
    var selected by rememberSaveable { mutableStateOf(initial ?: ActionOption.NONE.name) }
    val option = ActionOption.entries.firstOrNull { it.name == selected } ?: ActionOption.NONE
    val done: () -> Unit = { nav.popBackStack() }
    val reset: () -> Unit = { selected = ActionOption.NONE.name }
    if (option == ActionOption.NONE) {
        return ActionEditorExtensions(
            options = {
                for (choice in ActionOption.entries.drop(1)) {
                    StepwiseTextButton(text = stringResource(choice.label), onClick = { selected = choice.name })
                }
            },
        )
    }
    return ActionEditorExtensions(
        fields = { title ->
            Text(stringResource(option.label))
            when (option) {
                ActionOption.TIMER -> TimedFields(title, done, reset)
                ActionOption.REGULARITY -> RegularFields(title, done, reset)
                ActionOption.LIST -> ListFields(title, done, reset)
                ActionOption.NONE -> Unit
            }
        },
    )
}

@Composable
private fun TrackingControls(
    saved: Boolean,
    busy: Boolean,
    titleError: Boolean,
    done: () -> Unit,
    reset: () -> Unit,
) {
    LaunchedEffect(saved) { if (saved) done() }
    if (titleError) Text(stringResource(R.string.action_needs_name))
    StepwiseTextButton(
        text = stringResource(R.string.action_plain),
        onClick = reset,
        enabled = !busy && !saved,
    )
}

@Composable
private fun TimedFields(
    title: String,
    done: () -> Unit,
    reset: () -> Unit,
    model: ActivityFormViewModel = hiltViewModel(),
) {
    val state by model.state.collectAsStateWithLifecycle()
    TrackingControls(state.saved, state.isSubmitting, state.titleError && title.isBlank(), done, reset)
    ActivityActionFields(state, model::onLifeAreaSelected) {
        model.onTitleChanged(title)
        model.save()
    }
}

@Composable
private fun RegularFields(
    title: String,
    done: () -> Unit,
    reset: () -> Unit,
    model: HabitFormViewModel = hiltViewModel(),
) {
    val state by model.state.collectAsStateWithLifecycle()
    TrackingControls(state.saved, state.isSubmitting, state.titleError && title.isBlank(), done, reset)
    HabitActionFields(
        state,
        model::onTrackingChoiceChanged,
        model::onTargetValueChanged,
        model::onMetricSelected,
        model::onActivitySelected,
    ) {
        model.onTitleChanged(title)
        model.save()
    }
}

@Composable
private fun ListFields(
    title: String,
    done: () -> Unit,
    reset: () -> Unit,
    model: ProjectFormViewModel = hiltViewModel(),
) {
    val state by model.state.collectAsStateWithLifecycle()
    TrackingControls(state.saved, state.isSubmitting, state.titleError && title.isBlank(), done, reset)
    ProjectActionFields(state, model::onGoalSelected, model::onLifeAreaSelected, model::onArchivedChanged) {
        model.onTitleChanged(title)
        model.save()
    }
}
