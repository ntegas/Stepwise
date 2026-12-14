package com.stepwise.feature.goals

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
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
import com.stepwise.core.common.AppResult
import com.stepwise.core.common.toDisplayString
import com.stepwise.core.designsystem.component.StepwiseCard
import com.stepwise.core.designsystem.component.StepwiseErrorState
import com.stepwise.core.designsystem.component.StepwiseListRow
import com.stepwise.core.designsystem.component.StepwiseLoadingState
import com.stepwise.core.designsystem.component.StepwiseTextButton
import com.stepwise.core.designsystem.component.StepwiseTopBar
import com.stepwise.core.designsystem.component.StepwiseTopBarAction
import com.stepwise.core.designsystem.theme.StepwiseSpacing
import com.stepwise.core.model.GoalId
import com.stepwise.core.model.LifeAreaId
import com.stepwise.domain.usecase.AreaGoal
import com.stepwise.domain.usecase.AreaGoalAction

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LifeAreaGoalsRoute(
    onBack: () -> Unit,
    onGoalClick: (GoalId) -> Unit,
    onAddGoal: (LifeAreaId) -> Unit,
    onActionClick: (AreaGoalAction) -> Unit,
    onAddAction: (GoalId) -> Unit,
    viewModel: LifeAreaGoalsViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val area = (state as? AppResult.Success)?.value
    Scaffold(
        topBar = {
            StepwiseTopBar(
                title = area?.area?.name ?: stringResource(R.string.goals_life_areas),
                navigationAction =
                    StepwiseTopBarAction(
                        Icons.AutoMirrored.Filled.ArrowBack,
                        stringResource(R.string.goals_area_back),
                        onBack,
                    ),
                action =
                    area?.let {
                        StepwiseTopBarAction(Icons.Filled.Add, stringResource(R.string.goals_add_content_description)) {
                            onAddGoal(it.area.id)
                        }
                    },
            )
        },
    ) { padding ->
        val modifier = Modifier.padding(padding)
        when (state) {
            null -> StepwiseLoadingState(modifier = modifier, label = stringResource(R.string.goals_loading))
            is AppResult.Failure -> {
                StepwiseErrorState(modifier = modifier, message = stringResource(R.string.goals_error_generic))
            }
            is AppResult.Success -> {
                if (area == null) {
                    StepwiseErrorState(modifier = modifier, message = stringResource(R.string.goals_area_missing))
                } else {
                    LazyColumn(
                        modifier = modifier.padding(horizontal = StepwiseSpacing.medium),
                        verticalArrangement = Arrangement.spacedBy(StepwiseSpacing.small),
                    ) {
                        item {
                            Text(
                                text = stringResource(R.string.goals_title),
                                style = MaterialTheme.typography.titleLarge,
                                modifier = Modifier.padding(vertical = StepwiseSpacing.small),
                            )
                        }
                        if (area.goals.isEmpty()) {
                            item { Text(stringResource(R.string.goals_area_empty)) }
                        }
                        items(area.goals, key = { it.goal.id.value }) {
                            AreaGoalCard(it, onGoalClick, onActionClick, onAddAction)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AreaGoalCard(
    entry: AreaGoal,
    onGoalClick: (GoalId) -> Unit,
    onActionClick: (AreaGoalAction) -> Unit,
    onAddAction: (GoalId) -> Unit,
) {
    val goal = entry.goal
    StepwiseCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.fillMaxWidth().clickable { onGoalClick(goal.id) },
            verticalArrangement = Arrangement.spacedBy(StepwiseSpacing.extraSmall),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().heightIn(min = StepwiseSpacing.extraExtraLarge),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(goal.title, modifier = Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                Icon(
                    Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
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
        }
        AreaActions(entry.actions, onActionClick)
        StepwiseTextButton(
            text = stringResource(R.string.goals_area_add_action),
            onClick = { onAddAction(goal.id) },
        )
    }
}

@Composable
private fun AreaActions(
    actions: List<AreaGoalAction>,
    onActionClick: (AreaGoalAction) -> Unit,
) {
    if (actions.isEmpty()) return
    HorizontalDivider(modifier = Modifier.padding(vertical = StepwiseSpacing.small))
    Text(
        text = stringResource(R.string.goal_sources),
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    actions.forEachIndexed { index, action ->
        StepwiseListRow(
            label = action.title,
            onClick = { onActionClick(action) },
            isLast = index == actions.lastIndex,
        )
    }
}
