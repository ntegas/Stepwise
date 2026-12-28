@file:OptIn(ExperimentalMaterial3Api::class)

package com.stepwise.feature.progress

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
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
import com.stepwise.core.designsystem.component.StepwisePageHeader
import com.stepwise.core.designsystem.component.StepwiseSectionLabel
import com.stepwise.core.designsystem.component.StepwiseTextButton
import com.stepwise.core.designsystem.component.StepwiseTopBarAction
import com.stepwise.core.designsystem.theme.StepwiseDesign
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
            StepwisePageHeader(
                title = "",
                leading =
                    StepwiseTopBarAction(
                        Icons.Filled.Close,
                        stringResource(R.string.history_back_content_description),
                        onBack,
                    ),
                aside = {
                    Text(
                        stringResource(R.string.week_automatic),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                },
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
    BoxWithConstraints(modifier) {
        // Keep the action in the scrollable content when space for reading is limited.
        val pinPlan = maxHeight >= StepwiseSpacing.extraExtraLarge * MIN_REVIEW_ROWS * LocalDensity.current.fontScale
        Column {
            LazyColumn(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(StepwiseSpacing.medium),
            ) {
                item { WeekHeader(report) }
                item { WeekOverview(report) }
                item { WeekDetails(report, state.advice) }
                state.advice?.let { advice ->
                    item { AdviceCard(advice, onAddAction, onEditGoal, onIgnore) }
                }
                if (!pinPlan) item { PlanNextWeek(onNextWeek) }
            }
            if (pinPlan) PlanNextWeek(onNextWeek)
        }
    }
}

private const val MIN_REVIEW_ROWS = 8

@Composable
private fun PlanNextWeek(onNextWeek: () -> Unit) {
    Surface(
        modifier = Modifier.fillMaxWidth().padding(vertical = StepwiseSpacing.small),
        shape = CircleShape,
        onClick = onNextWeek,
        color = StepwiseDesign.current.ink,
        contentColor = StepwiseDesign.current.onInk,
    ) {
        Text(
            text = stringResource(R.string.week_plan),
            modifier = Modifier.fillMaxWidth().padding(StepwiseSpacing.medium),
            textAlign = TextAlign.Center,
            style = MaterialTheme.typography.titleMedium,
        )
    }
}

@Composable
private fun WeekHeader(report: WeekReport) {
    val period = report.period
    Text(
        stringResource(R.string.week_range, checkNotNull(period.start).toDisplayString(), period.end.toDisplayString()),
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Text(
        stringResource(R.string.week_title),
        modifier = Modifier.semantics { heading() },
        style = MaterialTheme.typography.headlineLarge,
    )
}

@Composable
private fun WeekOverview(report: WeekReport) {
    val execution = report.execution
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = if (execution == null) MaterialTheme.colorScheme.surface else MaterialTheme.colorScheme.primary,
    ) {
        Column(
            modifier = Modifier.padding(StepwiseSpacing.medium),
            verticalArrangement = Arrangement.spacedBy(StepwiseSpacing.extraSmall),
        ) {
            if (execution == null) {
                Text(stringResource(R.string.week_empty), style = MaterialTheme.typography.bodyMedium)
            } else {
                ExecutionHeading(execution, MaterialTheme.colorScheme.onPrimary)
            }
            report.plannedMinutes?.let {
                WeekLine(stringResource(R.string.week_planned_time), formatDurationMinutes(it))
            }
            report.recordedMinutes?.let {
                WeekLine(stringResource(R.string.week_recorded_time), formatDurationMinutes(it))
            }
        }
    }
}

@Composable
private fun WeekDetails(
    report: WeekReport,
    advice: WeekAdvice?,
) {
    StepwiseCard(modifier = Modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(StepwiseSpacing.small)) {
            WeekLine(stringResource(R.string.week_scheduled), report.scheduledCount.toString())
            if (report.activeGoals > 0) {
                HorizontalDivider()
                WeekLine(
                    stringResource(R.string.week_goals),
                    stringResource(R.string.week_fraction, report.goalsWithWork, report.activeGoals),
                )
            }
            if (report.mostTime.isNotEmpty()) {
                HorizontalDivider()
                WeekLine(
                    stringResource(R.string.week_area),
                    report.mostTime.joinToString(),
                    MaterialTheme.colorScheme.primary,
                )
            }
            if (advice != null) {
                HorizontalDivider()
                WeekLine(stringResource(R.string.week_behind), advice.goal.title, MaterialTheme.colorScheme.error)
            }
        }
        report.execution?.let { StatusDistribution(it.counts) }
    }
}

@Composable
private fun WeekLine(
    label: String,
    value: String,
    tint: Color = Color.Unspecified,
) {
    Row(
        modifier = Modifier.fillMaxWidth().semantics(mergeDescendants = true) {},
        horizontalArrangement = Arrangement.spacedBy(StepwiseSpacing.medium),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
        Text(
            value,
            color = tint,
            modifier = Modifier.weight(1f, fill = false),
            style = MaterialTheme.typography.titleMedium,
            textAlign = TextAlign.End,
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AdviceCard(
    advice: WeekAdvice,
    onAddAction: (GoalId) -> Unit,
    onEditGoal: (GoalId) -> Unit,
    onIgnore: (GoalId) -> Unit,
) {
    val goal = advice.goal
    val locale = LocalConfiguration.current.locales[0]
    StepwiseSectionLabel(
        stringResource(R.string.week_advice),
        Modifier.padding(bottom = StepwiseSpacing.small),
    )
    StepwiseCard(modifier = Modifier.fillMaxWidth()) {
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
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(StepwiseSpacing.small),
            verticalArrangement = Arrangement.spacedBy(StepwiseSpacing.extraSmall),
        ) {
            StepwiseButton(stringResource(R.string.week_add), { onAddAction(goal.id) })
            StepwiseOutlinedButton(stringResource(R.string.week_edit), { onEditGoal(goal.id) })
            StepwiseTextButton(stringResource(R.string.week_ignore), { onIgnore(goal.id) })
        }
        Text(
            stringResource(R.string.week_control),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
