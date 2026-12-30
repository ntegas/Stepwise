@file:OptIn(ExperimentalMaterial3Api::class)

package com.stepwise.app.routine

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.stepwise.app.R
import com.stepwise.core.designsystem.component.StepwiseEmptyState
import com.stepwise.core.designsystem.component.StepwiseErrorState
import com.stepwise.core.designsystem.component.StepwiseListRow
import com.stepwise.core.designsystem.component.StepwiseLoadingState
import com.stepwise.core.designsystem.component.StepwisePanelRow
import com.stepwise.core.designsystem.component.StepwiseTopBar
import com.stepwise.core.designsystem.component.StepwiseTopBarAction
import kotlinx.datetime.LocalDate

/**
 * NAVIGATION_FIX_PROMPTS.md Block 4 - "Все рутины". [onOpen] receives
 * [RoutineSummary.openDate], not just the routine's id: the caller (`routineNavGraph`) opens the
 * same day's agenda ([com.stepwise.app.navigation.routineDeepLinkRoute]) a Widget tap already
 * uses, so a Routine found here lands exactly where Today/Plan would actually show it next, not
 * on whatever date happens to be on screen when this list is opened.
 */
@Composable
internal fun RoutineListRoute(
    onBack: () -> Unit,
    onOpen: (id: String, date: LocalDate) -> Unit,
    viewModel: RoutineListViewModel = hiltViewModel(),
) {
    LaunchedEffect(Unit) { viewModel.refresh() }
    val state by viewModel.state.collectAsStateWithLifecycle()
    Scaffold(
        topBar = { RoutineListTopBar(onBack = onBack) },
    ) { padding ->
        val modifier = Modifier.fillMaxSize().padding(padding)
        when {
            state.loading -> StepwiseLoadingState(modifier)
            state.failed ->
                StepwiseErrorState(
                    message = stringResource(R.string.routine_list_error),
                    modifier = modifier,
                    retryLabel = stringResource(R.string.routine_list_retry),
                    onRetry = viewModel::refresh,
                )
            state.signedOut -> StepwiseEmptyState(stringResource(R.string.routine_list_signed_out), modifier)
            state.routines.isEmpty() -> StepwiseEmptyState(stringResource(R.string.routine_list_empty), modifier)
            else -> RoutineList(state.routines, onOpen, modifier)
        }
    }
}

@Composable
private fun RoutineList(
    routines: List<RoutineSummary>,
    onOpen: (id: String, date: LocalDate) -> Unit,
    modifier: Modifier,
) {
    LazyColumn(modifier = modifier) {
        itemsIndexed(routines, key = { _, routine -> routine.id }) { index, routine ->
            StepwisePanelRow(first = index == 0, last = index == routines.lastIndex) {
                StepwiseListRow(
                    label = routine.title,
                    onClick = { onOpen(routine.id, routine.openDate) },
                    trailingValue =
                        if (routine.hasUpcomingOccurrence) {
                            null
                        } else {
                            stringResource(
                                R.string.routine_list_not_scheduled,
                            )
                        },
                    isLast = true,
                )
            }
        }
    }
}

@Composable
private fun RoutineListTopBar(onBack: () -> Unit) {
    StepwiseTopBar(
        title = stringResource(R.string.routine_list_title),
        navigationAction =
            StepwiseTopBarAction(
                icon = Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = stringResource(R.string.routine_list_back),
                onClick = onBack,
            ),
    )
}
