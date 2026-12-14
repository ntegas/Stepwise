@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)

package com.stepwise.feature.goals
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.stepwise.core.calculation.PaceForecastResult
import com.stepwise.core.common.toDisplayString
import com.stepwise.core.designsystem.component.StepwiseAssistChip
import com.stepwise.core.designsystem.component.StepwiseCard
import com.stepwise.core.designsystem.component.StepwiseErrorState
import com.stepwise.core.designsystem.component.StepwiseLinearProgressIndicator
import com.stepwise.core.designsystem.component.StepwiseLoadingState
import com.stepwise.core.designsystem.component.StepwiseSegmentedControl
import com.stepwise.core.designsystem.component.StepwiseTopBar
import com.stepwise.core.designsystem.component.StepwiseTopBarAction
import com.stepwise.core.designsystem.theme.StepwiseLifeAreaColors
import com.stepwise.core.designsystem.theme.StepwiseSpacing
import com.stepwise.core.model.Goal
import com.stepwise.core.model.GoalId
import com.stepwise.core.model.LifeArea
import com.stepwise.core.model.LifeAreaId
import kotlin.math.roundToInt

@Composable
@Suppress("LongParameterList") // Each destination has its own navigation callback.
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
                navigationAction =
                    if (state !is GoalsListUiState.SignedOut) {
                        StepwiseTopBarAction(
                            icon = Icons.Filled.Search,
                            contentDescription = stringResource(R.string.goals_manage_search),
                            onClick = onSearchClick,
                        )
                    } else {
                        null
                    },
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
            modifier = Modifier.padding(padding),
        )
    }
}

@Composable
@Suppress("LongParameterList") // Each destination has its own navigation callback.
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
            )
        }
    }
}

@Composable
@Suppress("LongParameterList") // Each destination has its own navigation callback.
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
    modifier: Modifier = Modifier,
) {
    var segment by rememberSaveable { mutableStateOf(GoalsSegment.GOALS) }
    val goalsTitle = stringResource(R.string.goals_title)
    val lifeAreasTitle = stringResource(R.string.goals_life_areas)
    val activeHeader = stringResource(R.string.goals_section_active)
    val completedHeader = stringResource(R.string.goals_section_completed)
    val archivedHeader = stringResource(R.string.goals_section_archived)
    val isEmpty = state.active.isEmpty() && state.completed.isEmpty() && state.archived.isEmpty()
    Column(
        modifier = modifier.fillMaxSize().padding(horizontal = StepwiseSpacing.medium),
        verticalArrangement = Arrangement.spacedBy(StepwiseSpacing.medium),
    ) {
        StepwiseSegmentedControl(
            options = GoalsSegment.entries,
            selected = segment,
            optionLabel = { if (it == GoalsSegment.GOALS) goalsTitle else lifeAreasTitle },
            onSelectedChange = { segment = it },
        )
        key(segment) {
            LazyColumn(modifier = Modifier.fillMaxWidth().weight(1f)) {
                if (segment == GoalsSegment.LIFE_AREAS) {
                    item { LifeAreasSection(state.lifeAreas, onLifeAreaClick, onAddLifeArea, onLifePlanClick) }
                } else {
                    item {
                        GoalsLibrary(onActivitiesClick, onHabitsClick, onProjectsClick, onProgrammesClick, onInboxClick)
                    }
                    if (isEmpty) {
                        item {
                            Text(
                                text = stringResource(R.string.goals_empty),
                                style = MaterialTheme.typography.bodyMedium,
                            )
                        }
                    }
                    goalSection(state.active, activeHeader, onGoalClick, state)
                    goalSection(state.completed, completedHeader, onGoalClick, state)
                    goalSection(state.archived, archivedHeader, onGoalClick, state)
                }
            }
        }
    }
}

private enum class GoalsSegment { GOALS, LIFE_AREAS }

@Composable
private fun LifeAreasSection(
    areas: List<LifeArea>,
    onLifeAreaClick: (LifeAreaId) -> Unit,
    onAddLifeArea: () -> Unit,
    onLifePlanClick: () -> Unit,
) {
    FlowRow(
        modifier = Modifier.fillMaxWidth().padding(bottom = StepwiseSpacing.medium),
        horizontalArrangement = Arrangement.spacedBy(StepwiseSpacing.small),
    ) {
        areas.forEach { area -> StepwiseAssistChip(label = area.name, onClick = { onLifeAreaClick(area.id) }) }
        StepwiseAssistChip(label = stringResource(R.string.goals_add_life_area), onClick = onAddLifeArea)
        StepwiseAssistChip(label = stringResource(R.string.goals_manage_life_plan), onClick = onLifePlanClick)
    }
}

@Composable
private fun GoalsLibrary(
    onActivitiesClick: () -> Unit,
    onHabitsClick: () -> Unit,
    onProjectsClick: () -> Unit,
    onProgrammesClick: () -> Unit,
    onInboxClick: () -> Unit,
) {
    Text(
        text = stringResource(R.string.goals_library),
        style = MaterialTheme.typography.titleMedium,
        modifier = Modifier.padding(bottom = StepwiseSpacing.small),
    )
    Row(
        modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Min),
        horizontalArrangement = Arrangement.spacedBy(StepwiseSpacing.small),
    ) {
        LibraryTile(R.string.goals_manage_activities, Icons.Filled.Star, onActivitiesClick, Modifier.weight(1f))
        LibraryTile(R.string.goals_manage_habits, Icons.Filled.CheckCircle, onHabitsClick, Modifier.weight(1f))
        LibraryTile(
            R.string.goals_manage_projects,
            Icons.AutoMirrored.Filled.List,
            onProjectsClick,
            Modifier.weight(1f),
        )
    }
    FlowRow(
        modifier = Modifier.fillMaxWidth().padding(vertical = StepwiseSpacing.small),
        horizontalArrangement = Arrangement.spacedBy(StepwiseSpacing.small),
    ) {
        StepwiseAssistChip(label = stringResource(R.string.goals_manage_programmes), onClick = onProgrammesClick)
        StepwiseAssistChip(label = stringResource(R.string.goals_manage_inbox), onClick = onInboxClick)
    }
}

@Composable
private fun LibraryTile(
    label: Int,
    icon: ImageVector,
    onClick: () -> Unit,
    modifier: Modifier,
) {
    StepwiseCard(modifier = modifier.fillMaxHeight().clickable(onClick = onClick)) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(StepwiseSpacing.small),
        ) {
            val tint =
                when (label) {
                    R.string.goals_manage_activities -> MaterialTheme.colorScheme.secondary
                    R.string.goals_manage_habits -> StepwiseLifeAreaColors[HABITS_COLOR]
                    else -> StepwiseLifeAreaColors[PROJECTS_COLOR]
                }
            Icon(icon, contentDescription = null, tint = tint)
            Text(
                text = stringResource(label),
                textAlign = TextAlign.Center,
                style = MaterialTheme.typography.labelLarge,
            )
        }
    }
}

private const val HABITS_COLOR = 3
private const val PROJECTS_COLOR = 4

private fun LazyListScope.goalSection(
    goals: List<Goal>,
    header: String,
    onGoalClick: (GoalId) -> Unit,
    state: GoalsListUiState.Content,
) {
    if (goals.isEmpty()) return
    item {
        Row(
            modifier = Modifier.padding(vertical = StepwiseSpacing.small),
            horizontalArrangement = Arrangement.spacedBy(StepwiseSpacing.small),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                header,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(goals.size.toString(), style = MaterialTheme.typography.labelLarge)
        }
    }
    items(goals, key = { it.id.value }) { goal ->
        GoalRow(
            goal = goal,
            onGoalClick = onGoalClick,
            percent = state.progressByGoalId[goal.id],
            forecast = state.forecasts[goal.id],
            areas = state.lifeAreas,
        )
    }
}

@Composable
private fun GoalRow(
    goal: Goal,
    onGoalClick: (GoalId) -> Unit,
    percent: Double?,
    forecast: PaceForecastResult?,
    areas: List<LifeArea>,
) {
    StepwiseCard(
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(bottom = StepwiseSpacing.small)
                .clickable { onGoalClick(goal.id) },
    ) {
        Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(StepwiseSpacing.small)) {
            val area = areas.indexOfFirst { it.id == goal.lifeAreaId }
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalArrangement = Arrangement.spacedBy(StepwiseSpacing.extraSmall),
            ) {
                if (area >= 0) GoalAreaLabel(areas[area].name, area)
                GoalPacePill(goal.status, forecast)
            }
            Text(text = goal.title, style = MaterialTheme.typography.titleLarge)
            goal.targetValue?.let { target ->
                Text(
                    text = stringResource(R.string.goals_target_label, goalNumber(target), goal.unit.orEmpty()),
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
            goal.deadline?.let { deadline ->
                Text(
                    stringResource(R.string.goal_due, deadline.toDisplayString()),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            percent?.let {
                Text(
                    text = stringResource(R.string.goal_detail_progress_label, it.roundToInt()),
                    style = MaterialTheme.typography.bodySmall,
                )
                StepwiseLinearProgressIndicator(
                    progress = (it / GOAL_PERCENT_SCALE).toFloat(),
                    color = goalProgressColor(forecast),
                )
            }
        }
    }
}

@Composable
private fun GoalAreaLabel(
    name: String,
    index: Int,
) {
    Row(
        modifier = Modifier.padding(end = StepwiseSpacing.small),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(StepwiseSpacing.small),
    ) {
        val color = StepwiseLifeAreaColors[index % StepwiseLifeAreaColors.size]
        Spacer(Modifier.size(StepwiseSpacing.small).background(color, CircleShape))
        Text(name, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
