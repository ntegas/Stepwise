package com.stepwise.feature.goals

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.stepwise.core.common.AppResult
import com.stepwise.core.common.toDisplayString
import com.stepwise.core.designsystem.component.StepwiseErrorState
import com.stepwise.core.designsystem.component.StepwiseLoadingState
import com.stepwise.core.designsystem.component.StepwisePageHeader
import com.stepwise.core.designsystem.component.StepwisePanelRow
import com.stepwise.core.designsystem.component.StepwiseSectionLabel
import com.stepwise.core.designsystem.component.StepwiseTextButton
import com.stepwise.core.designsystem.component.StepwiseTile
import com.stepwise.core.designsystem.component.StepwiseTopBarAction
import com.stepwise.core.designsystem.theme.StepwiseDesign
import com.stepwise.core.designsystem.theme.StepwiseLifeAreaColors
import com.stepwise.core.designsystem.theme.StepwiseSpacing
import com.stepwise.core.model.GoalId
import com.stepwise.core.model.LifeAreaId
import com.stepwise.domain.usecase.AreaGoal
import com.stepwise.domain.usecase.AreaGoalAction
import com.stepwise.domain.usecase.LifeAreaGoals

@Composable
fun LifeAreaGoalsRoute(
    onBack: () -> Unit,
    onGoalClick: (GoalId) -> Unit,
    onAddGoal: (LifeAreaId) -> Unit,
    onActionClick: (AreaGoalAction) -> Unit,
    onAddAction: (GoalId) -> Unit,
    onEditAreaVision: (LifeAreaId) -> Unit,
    viewModel: LifeAreaGoalsViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val area = (state as? AppResult.Success)?.value
    val summary by viewModel.summary.collectAsStateWithLifecycle()
    Scaffold(
        topBar = { AreaHeader(area, onBack, onAddGoal, onEditAreaVision) },
    ) { padding ->
        val modifier = Modifier.padding(padding)
        when {
            state == null -> StepwiseLoadingState(modifier = modifier, label = stringResource(R.string.goals_loading))
            state is AppResult.Failure -> {
                StepwiseErrorState(modifier = modifier, message = stringResource(R.string.goals_error_generic))
            }
            area == null ->
                StepwiseErrorState(
                    modifier = modifier,
                    message = stringResource(R.string.goals_area_missing),
                )
            else -> {
                LazyColumn(
                    modifier = modifier.padding(horizontal = StepwiseDesign.current.gutter),
                    contentPadding = PaddingValues(bottom = StepwiseSpacing.large),
                ) {
                    item {
                        AreaMetrics(summary?.takeIf { it.user == area.area.userId }) { onEditAreaVision(area.area.id) }
                    }
                    item { AreaLabel(stringResource(R.string.goals_title)) }
                    if (area.goals.isEmpty()) {
                        item { Text(stringResource(R.string.goals_area_empty)) }
                    }
                    itemsIndexed(area.goals, key = { _, entry -> entry.goal.id.value }) { index, entry ->
                        StepwisePanelRow(first = index == 0, last = index == area.goals.lastIndex) {
                            AreaGoalRow(entry, onGoalClick, onAddAction)
                        }
                    }
                    val actions = area.goals.flatMap { entry -> entry.actions.map { it to entry.goal.title } }
                    if (actions.isNotEmpty()) {
                        item { AreaLabel(stringResource(R.string.goal_sources)) }
                        itemsIndexed(actions) { index, (action, goal) ->
                            StepwisePanelRow(first = index == 0, last = index == actions.lastIndex) {
                                AreaRow(action.title, goal, Icons.Filled.CheckCircle, StepwiseLifeAreaColors.last()) {
                                    onActionClick(action)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AreaHeader(
    area: LifeAreaGoals?,
    onBack: () -> Unit,
    onAddGoal: (LifeAreaId) -> Unit,
    onEditAreaVision: (LifeAreaId) -> Unit,
) {
    val add = stringResource(R.string.goals_add_content_description)
    StepwisePageHeader(
        title = area?.area?.name ?: stringResource(R.string.goals_life_areas),
        subtitle = if (area != null) stringResource(R.string.area_month) else null,
        leading =
            StepwiseTopBarAction(
                Icons.AutoMirrored.Filled.ArrowBack,
                stringResource(R.string.goals_area_back),
                onBack,
            ),
        actions =
            listOfNotNull(
                area?.let { StepwiseTopBarAction(Icons.Filled.Add, add) { onAddGoal(it.area.id) } },
            ),
        aside = {
            if (area != null) {
                StepwiseTextButton(
                    text = stringResource(R.string.area_vision),
                    onClick = { onEditAreaVision(area.area.id) },
                )
            }
        },
    )
}

@Composable
private fun AreaLabel(text: String) {
    StepwiseSectionLabel(text, Modifier.padding(top = StepwiseSpacing.large, bottom = StepwiseSpacing.small))
}

@Composable
private fun AreaGoalRow(
    entry: AreaGoal,
    onGoalClick: (GoalId) -> Unit,
    onAddAction: (GoalId) -> Unit,
) {
    val goal = entry.goal
    val targetValue = goal.targetValue
    val unit = goal.unit
    val target =
        if (targetValue != null && unit != null) {
            stringResource(R.string.goals_target_label, formatTargetValue(targetValue), unit)
        } else {
            null
        }
    val caption = listOfNotNull(target, goal.deadline?.toDisplayString()).joinToString(" · ")
    AreaRow(goal.title, caption, Icons.Filled.Star, StepwiseDesign.current.palette.goal) { onGoalClick(goal.id) }
    StepwiseTextButton(
        text = stringResource(R.string.goals_area_add_action),
        onClick = { onAddAction(goal.id) },
        modifier = Modifier.padding(start = StepwiseDesign.current.rhythm.tile + StepwiseSpacing.medium),
    )
}

@Composable
private fun AreaRow(
    title: String,
    caption: String,
    icon: ImageVector,
    tint: Color,
    onClick: () -> Unit,
) {
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .clickable(onClick = onClick)
                .padding(horizontal = StepwiseDesign.current.gutter, vertical = StepwiseDesign.current.rowPadding),
        horizontalArrangement = Arrangement.spacedBy(StepwiseDesign.current.gap),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        StepwiseTile(icon, tint)
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            if (caption.isNotBlank()) {
                Text(
                    caption,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Icon(
            Icons.AutoMirrored.Filled.KeyboardArrowRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
