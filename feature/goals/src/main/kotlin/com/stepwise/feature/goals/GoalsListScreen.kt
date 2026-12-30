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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.List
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.stepwise.core.calculation.PaceForecastResult
import com.stepwise.core.common.toDisplayString
import com.stepwise.core.designsystem.component.StepwiseAssistChip
import com.stepwise.core.designsystem.component.StepwiseCard
import com.stepwise.core.designsystem.component.StepwiseErrorState
import com.stepwise.core.designsystem.component.StepwiseIconBadge
import com.stepwise.core.designsystem.component.StepwiseLinearProgressIndicator
import com.stepwise.core.designsystem.component.StepwiseLoadingState
import com.stepwise.core.designsystem.component.StepwisePageHeader
import com.stepwise.core.designsystem.component.StepwisePanel
import com.stepwise.core.designsystem.component.StepwisePanelRow
import com.stepwise.core.designsystem.component.StepwiseSectionLabel
import com.stepwise.core.designsystem.component.StepwiseSegmentedControl
import com.stepwise.core.designsystem.component.StepwiseTopBarAction
import com.stepwise.core.designsystem.icon.stepwiseIconForKey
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
    onActivitiesClick: () -> Unit,
    onHabitsClick: () -> Unit,
    onLifePlanClick: () -> Unit,
    onProjectsClick: () -> Unit,
    onProgrammesClick: () -> Unit,
    onRoutinesClick: () -> Unit,
    onInboxClick: () -> Unit,
    onSearchClick: () -> Unit,
    viewModel: GoalsListViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    Scaffold(
        topBar = {
            StepwisePageHeader(
                title = stringResource(R.string.goals_title),
                actions =
                    if (state is GoalsListUiState.SignedOut) {
                        emptyList()
                    } else {
                        listOf(
                            StepwiseTopBarAction(
                                Icons.Filled.Search,
                                stringResource(R.string.goals_manage_search),
                                onSearchClick,
                            ),
                        )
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
            onRoutinesClick = onRoutinesClick,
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
    onRoutinesClick: () -> Unit,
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
                onRoutinesClick = onRoutinesClick,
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
    onRoutinesClick: () -> Unit,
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
        verticalArrangement = Arrangement.spacedBy(StepwiseSpacing.small),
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
                    lifeAreasSection(state, onLifeAreaClick, onAddLifeArea, onLifePlanClick)
                } else {
                    item {
                        GoalsLibrary(
                            onActivitiesClick,
                            onHabitsClick,
                            onProjectsClick,
                            onProgrammesClick,
                            onRoutinesClick,
                            onInboxClick,
                        )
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

private fun LazyListScope.lifeAreasSection(
    state: GoalsListUiState.Content,
    onLifeAreaClick: (LifeAreaId) -> Unit,
    onAddLifeArea: () -> Unit,
    onLifePlanClick: () -> Unit,
) {
    val areas = state.lifeAreas
    val linkedGoals = (state.active + state.completed).groupingBy { it.lifeAreaId }
    val counts = linkedGoals.eachCount()
    item {
        val hint = if (areas.isEmpty()) R.string.goals_area_first else R.string.goals_area_intro
        Text(stringResource(hint), color = MaterialTheme.colorScheme.onSurfaceVariant)
        FlowRow(
            modifier = Modifier.fillMaxWidth().padding(vertical = StepwiseSpacing.small),
            horizontalArrangement = Arrangement.spacedBy(StepwiseSpacing.small),
        ) {
            StepwiseAssistChip(label = stringResource(R.string.goals_add_life_area), onClick = onAddLifeArea)
            StepwiseAssistChip(label = stringResource(R.string.goals_manage_life_plan), onClick = onLifePlanClick)
        }
    }
    itemsIndexed(areas, key = { _, area -> area.id.value }) { index, area ->
        StepwisePanelRow(first = index == 0, last = index == areas.lastIndex) {
            Row(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .clickable { onLifeAreaClick(area.id) }
                        .padding(StepwiseSpacing.medium),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(StepwiseSpacing.medium),
            ) {
                StepwiseIconBadge(
                    icon = stepwiseIconForKey(area.icon),
                    backgroundColor = StepwiseLifeAreaColors[index % StepwiseLifeAreaColors.size],
                )
                Column(Modifier.weight(1f)) {
                    Text(area.name, style = MaterialTheme.typography.titleMedium)
                    Text(
                        stringResource(
                            R.string.goals_group_count,
                            stringResource(R.string.goals_title),
                            counts[area.id] ?: 0,
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Icon(
                    Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
@Suppress("LongParameterList") // Each destination has its own navigation callback.
private fun GoalsLibrary(
    onActivitiesClick: () -> Unit,
    onHabitsClick: () -> Unit,
    onProjectsClick: () -> Unit,
    onProgrammesClick: () -> Unit,
    onRoutinesClick: () -> Unit,
    onInboxClick: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Min),
        horizontalArrangement = Arrangement.spacedBy(StepwiseSpacing.small),
    ) {
        LibraryTile(
            R.string.goals_manage_activities_library,
            Icons.Filled.Star,
            onActivitiesClick,
            Modifier.weight(1f),
        )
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
        StepwiseAssistChip(label = stringResource(R.string.goals_manage_routines), onClick = onRoutinesClick)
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
    StepwisePanel(modifier = modifier.fillMaxHeight().clickable(onClick = onClick)) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(vertical = StepwiseSpacing.medium),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(StepwiseSpacing.small),
        ) {
            val tint =
                when (label) {
                    R.string.goals_manage_activities_library -> MaterialTheme.colorScheme.secondary
                    R.string.goals_manage_habits -> StepwiseLifeAreaColors[HABITS_COLOR]
                    else -> StepwiseLifeAreaColors[PROJECTS_COLOR]
                }
            Icon(icon, contentDescription = null, tint = tint)
            Text(
                text = stringResource(label),
                textAlign = TextAlign.Center,
                style = MaterialTheme.typography.labelMedium,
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
        StepwiseSectionLabel(
            stringResource(R.string.goals_group_count, header, goals.size),
            Modifier.padding(vertical = StepwiseSpacing.small),
        )
    }
    items(goals, key = { it.id.value }) { goal ->
        GoalRow(
            goal = goal,
            onGoalClick = onGoalClick,
            percent = state.progressByGoalId[goal.id],
            current = state.currentByGoalId[goal.id],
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
    current: Double?,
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
            GoalSummaryTitle(goal, current, percent)
            percent?.let {
                StepwiseLinearProgressIndicator(
                    progress = (it / GOAL_PERCENT_SCALE).toFloat().coerceIn(0f, 1f),
                    color = goalProgressColor(forecast),
                )
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(StepwiseSpacing.small)) {
                if (goal.targetValue != null && percent != null) {
                    Text(
                        stringResource(R.string.goal_detail_progress_label, percent.roundToInt()),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                goal.deadline?.let { deadline ->
                    Text(
                        stringResource(R.string.goal_due, deadline.toDisplayString()),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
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
        Text(
            name.uppercase(),
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Bold,
            color = color,
        )
    }
}
