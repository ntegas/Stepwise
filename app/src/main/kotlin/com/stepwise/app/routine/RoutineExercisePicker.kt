package com.stepwise.app.routine

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import com.stepwise.app.R
import com.stepwise.core.designsystem.component.StepwiseTextButton
import com.stepwise.core.designsystem.component.StepwiseTextField
import com.stepwise.core.model.ActivityId

private const val MAX_VISIBLE_EXERCISES = 8

@Composable
internal fun RoutineExercisePicker(
    state: RoutineEditorState,
    onSelect: (ActivityId) -> Unit,
) {
    var open by rememberSaveable { mutableStateOf(false) }
    var query by rememberSaveable { mutableStateOf("") }
    var visibleCount by rememberSaveable { mutableIntStateOf(MAX_VISIBLE_EXERCISES) }
    val available = state.activities.filterNot { it.archived || it.id in state.ordered }
    if (available.isEmpty()) return
    StepwiseTextButton(
        text = stringResource(if (open) R.string.routine_hide_exercise_search else R.string.routine_find_exercise),
        onClick = {
            open = !open
            query = ""
            visibleCount = MAX_VISIBLE_EXERCISES
        },
        enabled = !state.saving,
    )
    if (open) {
        StepwiseTextField(
            value = query,
            onValueChange = {
                query = it
                visibleCount = MAX_VISIBLE_EXERCISES
            },
            label = stringResource(R.string.routine_exercise_search),
            readOnly = state.saving,
        )
        val search = query.trim()
        if (search.isNotEmpty()) {
            val matches = available.filter { it.title.contains(search, ignoreCase = true) }
            matches.take(visibleCount).forEach { activity ->
                StepwiseTextButton(
                    text = stringResource(R.string.routine_add_activity, activity.title),
                    onClick = {
                        open = false
                        query = ""
                        onSelect(activity.id)
                    },
                    enabled = !state.saving,
                )
            }
            if (matches.isEmpty()) Text(stringResource(R.string.routine_no_exercise_matches))
            if (matches.size > visibleCount) {
                StepwiseTextButton(
                    text = stringResource(R.string.routine_show_more_exercises),
                    onClick = { visibleCount += MAX_VISIBLE_EXERCISES },
                )
            }
        }
    }
}
