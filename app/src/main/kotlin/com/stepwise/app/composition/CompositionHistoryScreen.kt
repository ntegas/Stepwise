@file:OptIn(ExperimentalMaterial3Api::class)

package com.stepwise.app.composition

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.stepwise.app.R
import com.stepwise.core.calculation.PeriodKind
import com.stepwise.core.common.toDisplayString
import com.stepwise.core.designsystem.component.StepwiseCard
import com.stepwise.core.designsystem.component.StepwiseErrorState
import com.stepwise.core.designsystem.component.StepwiseLoadingState
import com.stepwise.core.designsystem.component.StepwiseSingleSelectChipRow
import com.stepwise.core.designsystem.component.StepwiseTextButton
import com.stepwise.core.designsystem.component.StepwiseTopBar
import com.stepwise.core.designsystem.component.StepwiseTopBarAction
import com.stepwise.core.designsystem.theme.StepwiseSpacing
import com.stepwise.core.model.ExecutionStatus
import com.stepwise.domain.usecase.CompletionTarget
import com.stepwise.domain.usecase.CompositionPeriodDay
import kotlinx.coroutines.launch

@Composable
internal fun CompositionHistoryRoute(
    onBack: () -> Unit,
    model: CompositionHistoryViewModel = hiltViewModel(),
    archived: Boolean = false,
) {
    val state by model.state.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    var restoring by remember { mutableStateOf(false) }
    var restoreFailed by rememberSaveable { mutableStateOf(false) }
    Scaffold(
        topBar = {
            StepwiseTopBar(
                title = stringResource(R.string.composition_history_title),
                navigationAction =
                    StepwiseTopBarAction(
                        Icons.AutoMirrored.Filled.ArrowBack,
                        stringResource(R.string.routine_back),
                        onBack,
                    ),
            )
        },
    ) { padding ->
        val modifier = Modifier.fillMaxSize().padding(padding)
        when (val current = state) {
            CompositionHistoryState.Loading ->
                StepwiseLoadingState(modifier = modifier, label = stringResource(R.string.composition_history_loading))
            CompositionHistoryState.Unavailable ->
                StepwiseErrorState(message = stringResource(R.string.composition_history_error), modifier = modifier)
            is CompositionHistoryState.Content ->
                HistoryContent(current, model, modifier) {
                    if (archived) {
                        StepwiseTextButton(
                            text = stringResource(R.string.routine_archive_restore),
                            enabled = !restoring,
                            onClick = {
                                restoring = true
                                scope.launch {
                                    val success = model.restoreRoutine()
                                    restoring = false
                                    restoreFailed = !success
                                    if (success) onBack()
                                }
                            },
                        )
                        if (restoreFailed) Text(stringResource(R.string.routine_error))
                    }
                }
        }
    }
}

@Composable
private fun HistoryContent(
    state: CompositionHistoryState.Content,
    model: CompositionHistoryViewModel,
    modifier: Modifier,
    archiveAction: @Composable () -> Unit,
) {
    val days = state.history.days.filter { it.children.isNotEmpty() || it.onDemand.isNotEmpty() }
    LazyColumn(
        modifier = modifier.padding(horizontal = StepwiseSpacing.medium),
        verticalArrangement = Arrangement.spacedBy(StepwiseSpacing.small),
    ) {
        item {
            archiveAction()
            HistoryHeader(state, model)
        }
        if (days.isEmpty()) item { Text(stringResource(R.string.composition_history_empty)) }
        items(days, key = { it.date.toString() }) { day -> HistoryDay(day, state) }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun HistoryHeader(
    state: CompositionHistoryState.Content,
    model: CompositionHistoryViewModel,
) {
    val periods = listOf(PeriodKind.WEEK, PeriodKind.MONTH, PeriodKind.YEAR)
    val labels = periods.associateWith { stringResource(it.label()) }
    StepwiseSingleSelectChipRow(
        items = periods,
        selectedId = state.range.kind.name,
        itemId = { it.name },
        itemLabel = { checkNotNull(labels[it]) },
        onSelectedChange = { id -> id?.let { PeriodKind.valueOf(it) }?.let(model::select) },
    )
    val start = checkNotNull(state.range.start).toDisplayString()
    Text(stringResource(R.string.composition_history_range, start, state.range.end.toDisplayString()))
    FlowRow {
        TextButton(onClick = model::previous) { Text(stringResource(R.string.composition_history_previous)) }
        TextButton(onClick = model::next, enabled = state.canGoForward) {
            Text(stringResource(R.string.composition_history_next))
        }
    }
    // FB-W08/W09 user-flow review (HIGH): a composition with only on-demand children (no dated
    // placements at all in the period) always showed "Done 0 · Partial 0 · Not done 0 · Pending 0"
    // here - reading as "you did nothing" even when the Recorded executions line right below counts
    // real completed work. Only shown when there's actually something scheduled to report on.
    val hasScheduled = state.history.days.any { it.children.isNotEmpty() }
    if (hasScheduled) {
        val counts = state.history.adherence
        Text(
            stringResource(
                R.string.composition_history_adherence,
                counts.done,
                counts.partial,
                counts.missed,
                counts.pending,
            ),
            style = MaterialTheme.typography.bodyMedium,
        )
    }
    Text(stringResource(R.string.composition_history_actual, state.history.recordedExecutionIds.size))
}

@Composable
private fun HistoryDay(
    day: CompositionPeriodDay,
    state: CompositionHistoryState.Content,
) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    StepwiseCard(modifier = Modifier.fillMaxWidth()) {
        Column {
            TextButton(onClick = { expanded = !expanded }) {
                Text(stringResource(R.string.composition_history_day, day.date.toDisplayString(), day.title))
            }
            // FB-W08/W09 design review (HIGH): shown unconditionally, matching RoutineRow's own
            // same-outcome line on Today/Plan - a history screen's whole point is scanning a
            // period's adherence at a glance, which expanding every single day to learn defeats.
            Text(stringResource(day.outcome.label()))
            if (expanded) {
                day.children.forEach { row ->
                    HistoryAction(row.child.target, day.plannedStatus(row), state, optional = false)
                }
                day.onDemand.forEach { row -> HistoryAction(row.target, row.status, state, optional = true) }
            }
        }
    }
}

@Composable
private fun HistoryAction(
    target: CompletionTarget,
    status: ExecutionStatus?,
    state: CompositionHistoryState.Content,
    optional: Boolean,
) {
    val title =
        state.titles[target.sourceType to target.sourceId]
            ?: stringResource(R.string.routine_activity_unavailable)
    val outcome = stringResource(status.label())
    val format = if (optional) R.string.composition_history_optional_action else R.string.composition_history_action
    Text(stringResource(format, title, outcome))
}

private fun PeriodKind.label(): Int =
    when (this) {
        PeriodKind.WEEK -> R.string.composition_history_week
        PeriodKind.MONTH -> R.string.composition_history_month
        PeriodKind.YEAR -> R.string.composition_history_year
        PeriodKind.ALL_TIME -> error("All-time history is not a displayed option")
    }

private fun ExecutionStatus?.label(): Int =
    when (this) {
        ExecutionStatus.DONE -> R.string.routine_done
        ExecutionStatus.PARTIAL -> R.string.routine_partial
        ExecutionStatus.MISSED -> R.string.routine_not_done
        else -> R.string.composition_history_pending
    }
