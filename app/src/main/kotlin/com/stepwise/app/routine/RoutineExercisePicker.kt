package com.stepwise.app.routine

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableIntState
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.res.stringResource
import com.stepwise.app.R
import com.stepwise.core.designsystem.component.StepwiseTextButton
import com.stepwise.core.designsystem.component.StepwiseTextField
import com.stepwise.core.model.ActivityId

internal const val MAX_VISIBLE_EXERCISES = 8

internal class ExercisePickerFields(
    val open: MutableState<Boolean>,
    val query: MutableState<String>,
    val visibleCount: MutableIntState,
)

/**
 * Hoisted above the `LazyColumn` in `RoutineEditorRoute` (not inside [RoutineExercisePicker]'s
 * own composable - see its KDoc below): state local to a single `item { }` that also changes
 * that item's emitted content did not survive the item's own recomposition once toggled.
 */
@Composable
internal fun rememberExercisePickerFields(): ExercisePickerFields {
    val open = rememberSaveable { mutableStateOf(false) }
    val query = rememberSaveable { mutableStateOf("") }
    val visibleCount = rememberSaveable { mutableIntStateOf(MAX_VISIBLE_EXERCISES) }
    return remember { ExercisePickerFields(open, query, visibleCount) }
}

/**
 * `open`/`query`/`visibleCount` are hoisted to the caller (`RoutineEditorRoute`, same as
 * `pendingStep`) rather than kept in this composable's own `rememberSaveable` - this is called
 * from inside a single `LazyColumn` `item { }` (`RoutineEditorFooter`), and state owned here
 * that also changes this composable's own emitted content (the search field and its matches
 * appearing/disappearing) did not survive that item's own recomposition once toggled: the
 * button's label reliably flipped to its "open" text, but the field and matches right below it
 * never appeared in the live tree, reproducibly, across repeated runs. The dialog-based
 * `addingStep` toggle in the same file never hit this because a dialog composes in its own
 * window and never changes this item's own measured height.
 */
@Composable
internal fun RoutineExercisePicker(
    state: RoutineEditorState,
    open: Boolean,
    onOpenChange: (Boolean) -> Unit,
    query: String,
    onQueryChange: (String) -> Unit,
    visibleCount: Int,
    onVisibleCountChange: (Int) -> Unit,
    onSelect: (ActivityId) -> Unit,
) {
    val available = state.activities.filterNot { it.archived || it.id in state.ordered }
    if (available.isEmpty()) return
    StepwiseTextButton(
        text = stringResource(if (open) R.string.routine_hide_exercise_search else R.string.routine_find_exercise),
        onClick = {
            onOpenChange(!open)
            onQueryChange("")
            onVisibleCountChange(MAX_VISIBLE_EXERCISES)
        },
        enabled = !state.saving,
    )
    if (open) {
        StepwiseTextField(
            value = query,
            onValueChange = {
                onQueryChange(it)
                onVisibleCountChange(MAX_VISIBLE_EXERCISES)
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
                        onOpenChange(false)
                        onQueryChange("")
                        onSelect(activity.id)
                    },
                    enabled = !state.saving,
                )
            }
            if (matches.isEmpty()) Text(stringResource(R.string.routine_no_exercise_matches))
            if (matches.size > visibleCount) {
                StepwiseTextButton(
                    text = stringResource(R.string.routine_show_more_exercises),
                    onClick = { onVisibleCountChange(visibleCount + MAX_VISIBLE_EXERCISES) },
                )
            }
        }
    }
}
