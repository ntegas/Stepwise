@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)

package com.stepwise.feature.goals

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.stepwise.core.common.toDisplayString
import com.stepwise.core.designsystem.component.StepwiseAssistChip
import com.stepwise.core.designsystem.component.StepwiseCard
import com.stepwise.core.designsystem.component.StepwiseErrorState
import com.stepwise.core.designsystem.component.StepwiseLoadingState
import com.stepwise.core.designsystem.component.StepwiseTopBar
import com.stepwise.core.designsystem.component.StepwiseTopBarAction
import com.stepwise.core.designsystem.theme.StepwiseSpacing
import com.stepwise.core.model.Goal
import com.stepwise.core.model.GoalId
import com.stepwise.core.model.LifeArea
import com.stepwise.core.model.LifeAreaId
import com.stepwise.core.model.LifecycleStatus

@Composable
@Suppress("LongParameterList") // One nav callback per "Manage" row destination - its own genuine surface.
fun GoalsRoute(
    onGoalClick: (GoalId) -> Unit,
    onLifeAreaClick: (LifeAreaId) -> Unit,
    onAddLifeArea: () -> Unit,
    onAddGoalClick: () -> Unit,
    onActivitiesClick: () -> Unit,
    onHabitsClick: () -> Unit,
    onLifePlanClick: () -> Unit,
    onProjectsClick: () -> Unit,
    onProgrammesClick: () -> Unit,
    onInboxClick: () -> Unit,
    onSearchClick: () -> Unit,
    viewModel: GoalsListViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    Scaffold(
        topBar = {
            StepwiseTopBar(
                title = stringResource(R.string.goals_title),
                // FB-D03 (owner-approved redesign, DESIGN_HANDOFF.md §7.1): "Add Goal" moved
                // here from this screen's own FAB now that the global "+" renders on every tab,
                // including Goals - a FAB here would be a second, visually adjacent "+" doing
                // the same job the global one now does (the exact DEV-025 CRITICAL finding this
                // screen's FAB was originally added to avoid, just the other way around).
                // Hidden while SignedOut for the same reason the FAB was: this tab becomes
                // unreachable the instant sign-out happens (StepwiseNavHost pops to Sign In).
                action =
                    if (state !is GoalsListUiState.SignedOut) {
                        StepwiseTopBarAction(
                            icon = Icons.Filled.Add,
                            contentDescription = stringResource(R.string.goals_add_content_description),
                            onClick = onAddGoalClick,
                        )
                    } else {
                        null
                    },
            )
        },
    ) { padding ->
        GoalsListScreen(
            state = state,
            onGoalClick = onGoalClick,
            onLifeAreaClick = onLifeAreaClick,
            onAddLifeArea = onAddLifeArea,
            onActivitiesClick = onActivitiesClick,
            onHabitsClick = onHabitsClick,
            onLifePlanClick = onLifePlanClick,
            onProjectsClick = onProjectsClick,
            onProgrammesClick = onProgrammesClick,
            onInboxClick = onInboxClick,
            onSearchClick = onSearchClick,
            modifier = Modifier.padding(padding),
        )
    }
}

@Composable
@Suppress("LongParameterList") // One nav callback per "Manage" row destination - its own genuine surface.
fun GoalsListScreen(
    state: GoalsListUiState,
    onGoalClick: (GoalId) -> Unit,
    onLifeAreaClick: (LifeAreaId) -> Unit,
    onAddLifeArea: () -> Unit,
    onActivitiesClick: () -> Unit,
    onHabitsClick: () -> Unit,
    onLifePlanClick: () -> Unit,
    onProjectsClick: () -> Unit,
    onProgrammesClick: () -> Unit,
    onInboxClick: () -> Unit,
    onSearchClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    when (state) {
        is GoalsListUiState.Loading -> {
            StepwiseLoadingState(modifier = modifier, label = stringResource(R.string.goals_loading))
        }
        is GoalsListUiState.SignedOut -> Unit
        is GoalsListUiState.Error -> {
            StepwiseErrorState(modifier = modifier, message = stringResource(R.string.goals_error_generic))
        }
        is GoalsListUiState.Content -> {
            GoalsListContent(
                modifier = modifier,
                state = state,
                onGoalClick = onGoalClick,
                onLifeAreaClick = onLifeAreaClick,
                onAddLifeArea = onAddLifeArea,
                onActivitiesClick = onActivitiesClick,
                onHabitsClick = onHabitsClick,
                onLifePlanClick = onLifePlanClick,
                onProjectsClick = onProjectsClick,
                onProgrammesClick = onProgrammesClick,
                onInboxClick = onInboxClick,
                onSearchClick = onSearchClick,
            )
        }
    }
}

@Composable
@Suppress("LongParameterList") // One nav callback per "Manage" row destination - its own genuine surface.
private fun GoalsListContent(
    state: GoalsListUiState.Content,
    onGoalClick: (GoalId) -> Unit,
    onLifeAreaClick: (LifeAreaId) -> Unit,
    onAddLifeArea: () -> Unit,
    onActivitiesClick: () -> Unit,
    onHabitsClick: () -> Unit,
    onLifePlanClick: () -> Unit,
    onProjectsClick: () -> Unit,
    onProgrammesClick: () -> Unit,
    onInboxClick: () -> Unit,
    onSearchClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    // stringResource() is @Composable; LazyColumn's own content block is a plain
    // LazyListScope builder (not a @Composable scope itself - only item{}/items{} inside it
    // are), so these have to resolve out here, not as arguments evaluated inside that block.
    val activeHeader = stringResource(R.string.goals_section_active)
    val completedHeader = stringResource(R.string.goals_section_completed)
    val archivedHeader = stringResource(R.string.goals_section_archived)
    val isEmpty = state.active.isEmpty() && state.completed.isEmpty() && state.archived.isEmpty()
    LazyColumn(modifier = modifier.fillMaxSize().padding(StepwiseSpacing.medium)) {
        item { LifeAreasSection(state.lifeAreas, onLifeAreaClick, onAddLifeArea) }
        // Activities/Habits deliberately have no bottom-nav tab of their own
        // (/PRODUCT_CANON.md: no separate main tab per internal entity - they open from the
        // main screens instead). Surfaced here rather than Today/Plan, since GoalActivityLink
        // is specifically the Activity/Habit-to-Goal fan-out this screen already cares about.
        // DEV-021 adds Life Plan to this same row for the same reason - no bottom-nav tab of
        // its own either (/PRODUCT_CANON.md's "reviewed occasionally, not daily" framing).
        item {
            ManageRow(
                onActivitiesClick = onActivitiesClick,
                onHabitsClick = onHabitsClick,
                onLifePlanClick = onLifePlanClick,
                onProjectsClick = onProjectsClick,
                onProgrammesClick = onProgrammesClick,
                onInboxClick = onInboxClick,
                onSearchClick = onSearchClick,
            )
        }
        if (isEmpty) {
            item { Text(text = stringResource(R.string.goals_empty), style = MaterialTheme.typography.bodyMedium) }
        } else {
            goalSection(state.active, activeHeader, onGoalClick, state.progressByGoalId)
            goalSection(state.completed, completedHeader, onGoalClick, state.progressByGoalId)
            goalSection(state.archived, archivedHeader, onGoalClick, state.progressByGoalId)
        }
    }
}

@Composable
private fun LifeAreasSection(
    areas: List<LifeArea>,
    onLifeAreaClick: (LifeAreaId) -> Unit,
    onAddLifeArea: () -> Unit,
) {
    Text(text = stringResource(R.string.goals_life_areas), style = MaterialTheme.typography.titleMedium)
    FlowRow(
        modifier = Modifier.fillMaxWidth().padding(bottom = StepwiseSpacing.medium),
        horizontalArrangement = Arrangement.spacedBy(StepwiseSpacing.small),
    ) {
        areas.forEach { area -> StepwiseAssistChip(label = area.name, onClick = { onLifeAreaClick(area.id) }) }
        StepwiseAssistChip(label = stringResource(R.string.goals_add_life_area), onClick = onAddLifeArea)
    }
}

@Composable
@Suppress("LongParameterList") // One nav callback per "Manage" row destination - its own genuine surface.
private fun ManageRow(
    onActivitiesClick: () -> Unit,
    onHabitsClick: () -> Unit,
    onLifePlanClick: () -> Unit,
    onProjectsClick: () -> Unit,
    onProgrammesClick: () -> Unit,
    onInboxClick: () -> Unit,
    onSearchClick: () -> Unit,
) {
    // DEV-018 review, design reviewer, MEDIUM: two bare chips directly above the Goal-status
    // sections risked reading as "filter Goals by Activities/Habits" (StepwiseFilterChip's own
    // established in-place-filter role elsewhere in this diff) rather than "navigate away to
    // manage these" - a short label makes the navigation intent explicit.
    Text(
        text = stringResource(R.string.goals_manage_label),
        style = MaterialTheme.typography.labelLarge,
        modifier = Modifier.padding(bottom = StepwiseSpacing.extraSmall),
    )
    // DEV-023 review (design reviewer, MEDIUM): a 4th chip (Projects) made this Row's
    // un-scrollable fillMaxWidth risk clipping on narrow screens. A first fix tried
    // horizontalScroll, but that hides the overflowing chip behind a scroll gesture with no
    // visual cue it exists - exactly wrong for the one chip this task exists to add. FlowRow
    // wraps onto a second line instead, so every chip stays visible with no discoverability
    // problem and no new scroll affordance to learn.
    FlowRow(
        modifier = Modifier.fillMaxWidth().padding(bottom = StepwiseSpacing.medium),
        horizontalArrangement = Arrangement.spacedBy(StepwiseSpacing.small),
        verticalArrangement = Arrangement.spacedBy(StepwiseSpacing.extraSmall),
    ) {
        StepwiseAssistChip(label = stringResource(R.string.goals_manage_activities), onClick = onActivitiesClick)
        StepwiseAssistChip(label = stringResource(R.string.goals_manage_habits), onClick = onHabitsClick)
        StepwiseAssistChip(label = stringResource(R.string.goals_manage_life_plan), onClick = onLifePlanClick)
        StepwiseAssistChip(label = stringResource(R.string.goals_manage_projects), onClick = onProjectsClick)
        StepwiseAssistChip(label = stringResource(R.string.goals_manage_programmes), onClick = onProgrammesClick)
        StepwiseAssistChip(label = stringResource(R.string.goals_manage_inbox), onClick = onInboxClick)
        StepwiseAssistChip(label = stringResource(R.string.goals_manage_search), onClick = onSearchClick)
    }
}

private fun LazyListScope.goalSection(
    goals: List<Goal>,
    header: String,
    onGoalClick: (GoalId) -> Unit,
    progressByGoalId: Map<GoalId, Double>,
) {
    if (goals.isEmpty()) return
    item { Text(text = header, style = MaterialTheme.typography.titleMedium) }
    items(goals, key = { it.id.value }) { goal ->
        GoalRow(goal = goal, onGoalClick = onGoalClick, percent = progressByGoalId[goal.id])
    }
}

@Composable
private fun GoalRow(
    goal: Goal,
    onGoalClick: (GoalId) -> Unit,
    percent: Double?,
) {
    StepwiseCard(
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(bottom = StepwiseSpacing.small)
                .clickable { onGoalClick(goal.id) },
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column {
                Text(text = goal.title, style = MaterialTheme.typography.titleMedium)
                val targetValue = goal.targetValue
                val unit = goal.unit
                // Goal is defined in :core:model, a different module - Kotlin won't smart-cast
                // its nullable properties across a module boundary, so bind to locals first.
                if (targetValue != null && unit != null) {
                    Text(
                        text = stringResource(R.string.goals_target_label, formatTargetValue(targetValue), unit),
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
                goal.deadline?.let { deadline ->
                    Text(text = deadline.toDisplayString(), style = MaterialTheme.typography.bodySmall)
                }
                // FB-D04 slice 4b - reuses GoalDetailScreen's own goal_detail_progress_label
                // string (same module) rather than a second copy of the same text.
                percent?.let {
                    Text(
                        text = stringResource(R.string.goal_detail_progress_label, it.toInt()),
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
            if (goal.status == LifecycleStatus.PAUSED) {
                StepwiseAssistChip(label = stringResource(R.string.goals_status_paused), onClick = {})
            }
        }
    }
}
