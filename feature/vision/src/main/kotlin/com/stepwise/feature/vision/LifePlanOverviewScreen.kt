package com.stepwise.feature.vision

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.stepwise.core.common.formatDurationMinutes
import com.stepwise.core.designsystem.component.StepwiseAssistChip
import com.stepwise.core.designsystem.component.StepwiseCard
import com.stepwise.core.designsystem.component.StepwiseErrorState
import com.stepwise.core.designsystem.component.StepwiseLinearProgressIndicator
import com.stepwise.core.designsystem.component.StepwiseLoadingState
import com.stepwise.core.designsystem.theme.StepwiseLifeAreaColors
import com.stepwise.core.designsystem.theme.StepwiseSpacing
import com.stepwise.core.model.LifeAreaId
import com.stepwise.domain.usecase.GoalCountsByStatus
import com.stepwise.domain.usecase.LifeAreaBalance
import com.stepwise.domain.usecase.LifeAreaOverview
import com.stepwise.domain.usecase.LifeBalanceOverview
import com.stepwise.domain.usecase.LifePlanOverview
import kotlin.math.roundToInt

@Composable
fun LifePlanRoute(
    onEditWholeLifeVision: () -> Unit,
    onEditAreaVision: (LifeAreaId) -> Unit,
    onManageLifeAreas: () -> Unit,
    viewModel: LifePlanOverviewViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    Scaffold { padding ->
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
                lifeBalance = state.lifeBalance,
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
    lifeBalance: LifeBalanceOverview?,
    onEditWholeLifeVision: () -> Unit,
    onEditAreaVision: (LifeAreaId) -> Unit,
    onManageLifeAreas: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val areasHeader = stringResource(R.string.life_plan_areas_header)
    // Keyed by LifeAreaId, not iterated in lockstep with overview.areas - lifeBalance.areas also
    // carries the Unmapped bucket (lifeArea == null), which has no Vision-overview card to attach
    // to here, and the two lists can briefly disagree anyway while lifeBalance's own one-shot
    // fetch is still in flight (null until then, per LifePlanOverviewUiState's own KDoc).
    val balanceEntries = lifeBalance?.areas?.mapNotNull { balance -> balance.lifeArea?.id?.let { it to balance } }
    val balanceByAreaId = balanceEntries?.toMap()
    LazyColumn(modifier = modifier.fillMaxSize().padding(StepwiseSpacing.medium)) {
        item {
            Text(
                text = stringResource(R.string.life_plan_title),
                style = MaterialTheme.typography.headlineLarge,
                modifier = Modifier.padding(bottom = StepwiseSpacing.medium),
            )
        }
        item { VisionCard(content = overview.wholeLifeVision?.content, onClick = onEditWholeLifeVision) }
        val minutes = overview.areas.map { balanceByAreaId?.get(it.lifeArea.id)?.attentionMinutes ?: 0.0 }
        if (minutes.any { it > 0 }) item { AttentionBar(minutes) }
        item {
            Row(
                modifier =
                    Modifier.fillMaxWidth().padding(top = StepwiseSpacing.medium, bottom = StepwiseSpacing.small),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(text = areasHeader, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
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
            itemsIndexed(overview.areas, key = { _, area -> area.lifeArea.id.value }) { index, area ->
                LifeAreaOverviewCard(
                    area = area,
                    index = index,
                    balance = balanceByAreaId?.get(area.lifeArea.id),
                    onClick = { onEditAreaVision(area.lifeArea.id) },
                )
            }
        }
    }
}

@Composable
private fun VisionCard(
    content: String?,
    onClick: () -> Unit,
) {
    Text(
        text = stringResource(R.string.life_plan_vision_header),
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(bottom = StepwiseSpacing.small),
    )
    Surface(
        modifier = Modifier.fillMaxWidth(),
        onClick = onClick,
        color = MaterialTheme.colorScheme.onPrimaryContainer,
        contentColor = MaterialTheme.colorScheme.primaryContainer,
        shape = MaterialTheme.shapes.large,
    ) {
        Column(Modifier.padding(StepwiseSpacing.medium)) {
            Text(
                text = content?.takeIf { it.isNotBlank() } ?: stringResource(R.string.life_plan_vision_empty),
                style = MaterialTheme.typography.titleMedium,
            )
            if (!content.isNullOrBlank()) {
                Row(
                    modifier = Modifier.padding(top = StepwiseSpacing.medium),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(stringResource(R.string.life_plan_edit_vision), style = MaterialTheme.typography.labelLarge)
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null)
                }
            }
        }
    }
}

@Composable
private fun AttentionBar(minutes: List<Double>) {
    StepwiseCard(Modifier.fillMaxWidth().padding(top = StepwiseSpacing.medium)) {
        Text(stringResource(R.string.life_plan_time), style = MaterialTheme.typography.labelLarge)
        Row(
            Modifier
                .fillMaxWidth()
                .padding(
                    top = StepwiseSpacing.small,
                ).height(StepwiseSpacing.medium)
                .clip(CircleShape),
        ) {
            minutes.forEachIndexed { index, value ->
                if (value > 0) {
                    Spacer(
                        Modifier.weight(value.toFloat()).height(StepwiseSpacing.medium).background(areaColor(index)),
                    )
                }
            }
        }
    }
}

private fun areaColor(index: Int) = StepwiseLifeAreaColors[index % StepwiseLifeAreaColors.size]

@Composable
private fun LifeAreaOverviewCard(
    area: LifeAreaOverview,
    index: Int,
    balance: LifeAreaBalance?,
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
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(StepwiseSpacing.small),
            ) {
                Spacer(Modifier.size(StepwiseSpacing.medium).background(areaColor(index), CircleShape))
                Text(area.lifeArea.name, modifier = Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                Icon(
                    Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            area.vision?.content?.takeIf { it.isNotBlank() }?.let { content ->
                Text(text = content, style = MaterialTheme.typography.bodySmall)
            }
            Text(
                text = formatGoalCounts(area.goalCounts),
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(top = StepwiseSpacing.extraSmall),
            )
            balance?.let { LifeAreaBalanceDetails(it) }
        }
    }
}

@Composable
private fun LifeAreaBalanceDetails(balance: LifeAreaBalance) {
    Column(
        modifier = Modifier.padding(top = StepwiseSpacing.extraSmall),
        verticalArrangement = Arrangement.spacedBy(StepwiseSpacing.extraSmall),
    ) {
        balance.attentionMinutes?.let { minutes ->
            Text(
                text = stringResource(R.string.life_plan_area_attention, formatDurationMinutes(minutes.roundToInt())),
                style = MaterialTheme.typography.bodyMedium,
            )
        }
        balance.executionRate?.let { rate ->
            Text(
                text = stringResource(R.string.life_plan_area_execution, rate.roundToInt()),
                style = MaterialTheme.typography.bodyMedium,
            )
            StepwiseLinearProgressIndicator(progress = (rate / PERCENT_SCALE).toFloat())
        }
        balance.attentionTrendPercent?.let { trend ->
            Text(
                text = stringResource(R.string.life_plan_area_attention_trend, trend.roundToInt()),
                style = MaterialTheme.typography.bodySmall,
            )
        }
    }
}

private const val PERCENT_SCALE = 100.0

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
