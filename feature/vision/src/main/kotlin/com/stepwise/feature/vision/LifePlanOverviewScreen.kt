@file:OptIn(ExperimentalMaterial3Api::class)

package com.stepwise.feature.vision

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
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
import com.stepwise.core.designsystem.component.StepwiseAssistChip
import com.stepwise.core.designsystem.component.StepwiseCard
import com.stepwise.core.designsystem.component.StepwiseErrorState
import com.stepwise.core.designsystem.component.StepwiseLoadingState
import com.stepwise.core.designsystem.component.StepwiseTopBar
import com.stepwise.core.designsystem.theme.StepwiseSpacing
import com.stepwise.core.model.LifeAreaId
import com.stepwise.domain.usecase.GoalCountsByStatus
import com.stepwise.domain.usecase.LifeAreaOverview
import com.stepwise.domain.usecase.LifePlanOverview

@Composable
fun LifePlanRoute(
    onEditWholeLifeVision: () -> Unit,
    onEditAreaVision: (LifeAreaId) -> Unit,
    onManageLifeAreas: () -> Unit,
    viewModel: LifePlanOverviewViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    Scaffold(topBar = { StepwiseTopBar(title = stringResource(R.string.life_plan_title)) }) { padding ->
        LifePlanOverviewScreen(
            state = state,
            onEditWholeLifeVision = onEditWholeLifeVision,
            onEditAreaVision = onEditAreaVision,
            onManageLifeAreas = onManageLifeAreas,
            modifier = Modifier.padding(padding),
        )
    }
}

@Composable
fun LifePlanOverviewScreen(
    state: LifePlanOverviewUiState,
    onEditWholeLifeVision: () -> Unit,
    onEditAreaVision: (LifeAreaId) -> Unit,
    onManageLifeAreas: () -> Unit,
    modifier: Modifier = Modifier,
) {
    when (state) {
        is LifePlanOverviewUiState.Loading -> {
            StepwiseLoadingState(modifier = modifier, label = stringResource(R.string.life_plan_loading))
        }
        is LifePlanOverviewUiState.SignedOut -> Unit
        is LifePlanOverviewUiState.Error -> {
            StepwiseErrorState(modifier = modifier, message = stringResource(R.string.life_plan_error_generic))
        }
        is LifePlanOverviewUiState.Content -> {
            LifePlanOverviewContent(
                modifier = modifier,
                overview = state.overview,
                onEditWholeLifeVision = onEditWholeLifeVision,
                onEditAreaVision = onEditAreaVision,
                onManageLifeAreas = onManageLifeAreas,
            )
        }
    }
}

@Composable
private fun LifePlanOverviewContent(
    overview: LifePlanOverview,
    onEditWholeLifeVision: () -> Unit,
    onEditAreaVision: (LifeAreaId) -> Unit,
    onManageLifeAreas: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val areasHeader = stringResource(R.string.life_plan_areas_header)
    LazyColumn(modifier = modifier.fillMaxSize().padding(StepwiseSpacing.medium)) {
        item { VisionCard(content = overview.wholeLifeVision?.content, onClick = onEditWholeLifeVision) }
        item {
            Row(
                modifier =
                    Modifier.fillMaxWidth().padding(top = StepwiseSpacing.medium, bottom = StepwiseSpacing.small),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(text = areasHeader, style = MaterialTheme.typography.titleMedium)
                StepwiseAssistChip(label = stringResource(R.string.life_plan_manage_areas), onClick = onManageLifeAreas)
            }
        }
        if (overview.areas.isEmpty()) {
            item {
                Text(
                    text = stringResource(R.string.life_plan_areas_empty),
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        } else {
            items(overview.areas, key = { it.lifeArea.id.value }) { area ->
                LifeAreaOverviewCard(area = area, onClick = { onEditAreaVision(area.lifeArea.id) })
            }
        }
    }
}

@Composable
private fun VisionCard(
    content: String?,
    onClick: () -> Unit,
) {
    StepwiseCard(modifier = Modifier.fillMaxWidth().clickable(onClick = onClick)) {
        Text(text = stringResource(R.string.life_plan_vision_header), style = MaterialTheme.typography.titleMedium)
        Text(
            text = content?.takeIf { it.isNotBlank() } ?: stringResource(R.string.life_plan_vision_empty),
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.padding(top = StepwiseSpacing.extraSmall),
        )
    }
}

@Composable
private fun LifeAreaOverviewCard(
    area: LifeAreaOverview,
    onClick: () -> Unit,
) {
    StepwiseCard(
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(bottom = StepwiseSpacing.small)
                .clickable(onClick = onClick),
    ) {
        Column {
            Text(text = area.lifeArea.name, style = MaterialTheme.typography.titleMedium)
            area.vision?.content?.takeIf { it.isNotBlank() }?.let { content ->
                Text(text = content, style = MaterialTheme.typography.bodySmall)
            }
            Text(
                text = formatGoalCounts(area.goalCounts),
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(top = StepwiseSpacing.extraSmall),
            )
        }
    }
}

// Paused is surfaced too, not folded silently into "active" or dropped — PRODUCT_CANON.md §13
// treats Paused as a meaningfully distinct state, not a lesser form of Active/Done (the same
// reasoning GoalsListScreen's own Paused chip already follows). Only appended when non-zero so
// the common "no paused goals" case stays a plain two-number summary (DEV-021 design review,
// MEDIUM — the first draft computed this count and silently dropped it on this one screen).
@Composable
private fun formatGoalCounts(counts: GoalCountsByStatus): String {
    val base = stringResource(R.string.life_plan_area_goal_counts, counts.active, counts.completed)
    return if (counts.paused > 0) {
        base + stringResource(R.string.life_plan_area_goal_counts_paused_suffix, counts.paused)
    } else {
        base
    }
}
