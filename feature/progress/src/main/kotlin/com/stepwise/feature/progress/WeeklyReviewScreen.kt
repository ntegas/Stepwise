@file:OptIn(ExperimentalMaterial3Api::class)

package com.stepwise.feature.progress

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.stepwise.core.common.formatDurationMinutes
import com.stepwise.core.common.formatGoalNumber
import com.stepwise.core.common.toDisplayString
import com.stepwise.core.designsystem.component.StepwiseButton
import com.stepwise.core.designsystem.component.StepwiseCard
import com.stepwise.core.designsystem.component.StepwiseErrorState
import com.stepwise.core.designsystem.component.StepwiseLoadingState
import com.stepwise.core.designsystem.component.StepwiseOutlinedButton
import com.stepwise.core.designsystem.component.StepwiseTextButton
import com.stepwise.core.designsystem.component.StepwiseTopBar
import com.stepwise.core.designsystem.component.StepwiseTopBarAction
import com.stepwise.core.designsystem.theme.StepwiseSpacing
import com.stepwise.core.model.GoalId

@Composable
fun WeeklyReviewRoute(
    onBack: () -> Unit,
    onNextWeek: () -> Unit,
    onAddAction: (GoalId) -> Unit,
    onEditGoal: (GoalId) -> Unit,
    viewModel: WeeklyReviewViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    var ignoredGoal by rememberSaveable { mutableStateOf<String?>(null) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.refresh() }
    Scaffold(
        topBar = {
            StepwiseTopBar(
                title = stringResource(R.string.week_review),
                navigationAction =
                    StepwiseTopBarAction(
                        icon = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = stringResource(R.string.history_back_content_description),
                        onClick = onBack,
                    ),
            )
        },
    ) { padding ->
        val body = Modifier.padding(padding).fillMaxSize().padding(horizontal = StepwiseSpacing.medium)
        when (val result = state) {
            WeekState.Loading -> StepwiseLoadingState(modifier = body)
            WeekState.Failed ->
                StepwiseErrorState(
                    message = stringResource(R.string.progress_error_generic),
                    modifier = body,
                    retryLabel = stringResource(R.string.week_retry),
                    onRetry = viewModel::refresh,
                )
            is WeekState.Ready ->
                WeekContent(
                    result.copy(advice = result.advice?.takeUnless { it.goal.id.value == ignoredGoal }),
                    onNextWeek,
                    onAddAction,
                    onEditGoal,
                    body,
                    onIgnore = { ignoredGoal = it.value },
                )
        }
    }
}

@Composable
private fun WeekContent(
    state: WeekState.Ready,
    onNextWeek: () -> Unit,
    onAddAction: (GoalId) -> Unit,
    onEditGoal: (GoalId) -> Unit,
    modifier: Modifier,
    onIgnore: (GoalId) -> Unit,
) {
    val report = state.report
    val period = report.period
    LazyColumn(modifier = modifier, verticalArrangement = Arrangement.spacedBy(StepwiseSpacing.small)) {
        item {
            Text(
                stringResource(
                    R.string.week_range,
                    checkNotNull(period.start).toDisplayString(),
                    period.end.toDisplayString(),
                ),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
            )
            Text(stringResource(R.string.week_title), style = MaterialTheme.typography.headlineLarge)
        }
        executionSummary(report.execution)
        if (report.execution == null) {
            item { Text(stringResource(R.string.week_empty), style = MaterialTheme.typography.bodyMedium) }
        }
        item { WeekDetails(report) }
        state.advice?.let { advice ->
            item { AdviceCard(advice, onAddAction, onEditGoal, onIgnore) }
        }
        item {
            StepwiseButton(
                text = stringResource(R.string.week_plan),
                onClick = onNextWeek,
                modifier = Modifier.fillMaxWidth().padding(vertical = StepwiseSpacing.medium),
            )
        }
    }
}

@Composable
private fun WeekDetails(report: WeekReport) {
    StepwiseCard(modifier = Modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(StepwiseSpacing.small)) {
            WeekLine(stringResource(R.string.week_scheduled), report.scheduledCount.toString())
            report.plannedMinutes?.let {
                WeekLine(
                    stringResource(R.string.week_planned_time),
                    formatDurationMinutes(it),
                )
            }
            report.recordedMinutes?.let {
                WeekLine(
                    stringResource(R.string.week_recorded_time),
                    formatDurationMinutes(it),
                )
            }
            if (report.activeGoals > 0) {
                WeekLine(
                    stringResource(R.string.week_goals),
                    stringResource(R.string.week_fraction, report.goalsWithWork, report.activeGoals),
                )
            }
            if (report.mostTime.isNotEmpty()) {
                WeekLine(stringResource(R.string.week_area), report.mostTime.joinToString())
            }
        }
    }
}

@Composable
private fun WeekLine(
    label: String,
    value: String,
) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(StepwiseSpacing.medium)) {
        Text(label, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
        Text(value, modifier = Modifier.weight(1f, fill = false), style = MaterialTheme.typography.titleSmall)
    }
}

@Composable
private fun AdviceCard(
    advice: WeekAdvice,
    onAddAction: (GoalId) -> Unit,
    onEditGoal: (GoalId) -> Unit,
    onIgnore: (GoalId) -> Unit,
) {
    val goal = advice.goal
    val locale = LocalConfiguration.current.locales[0]
    StepwiseCard(modifier = Modifier.fillMaxWidth()) {
        Text(
            stringResource(R.string.week_advice),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary,
        )
        Text(goal.title, style = MaterialTheme.typography.titleLarge)
        Text(
            stringResource(
                R.string.week_pace,
                formatGoalNumber(advice.pace.requiredPacePerWeek, locale, rate = true),
                formatGoalNumber(advice.pace.currentPacePerWeek, locale, rate = true),
                goal.unit.orEmpty(),
            ),
            modifier = Modifier.padding(vertical = StepwiseSpacing.small),
        )
        StepwiseButton(stringResource(R.string.week_add), { onAddAction(goal.id) }, Modifier.fillMaxWidth())
        StepwiseOutlinedButton(stringResource(R.string.week_edit), { onEditGoal(goal.id) }, Modifier.fillMaxWidth())
        StepwiseTextButton(stringResource(R.string.week_ignore), { onIgnore(goal.id) }, Modifier.fillMaxWidth())
    }
}
