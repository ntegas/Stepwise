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
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Search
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.stepwise.core.common.formatDurationMinutes
import com.stepwise.core.designsystem.component.StepwiseErrorState
import com.stepwise.core.designsystem.component.StepwiseLinearProgressIndicator
import com.stepwise.core.designsystem.component.StepwiseLoadingState
import com.stepwise.core.designsystem.component.StepwisePageHeader
import com.stepwise.core.designsystem.component.StepwisePanel
import com.stepwise.core.designsystem.component.StepwisePanelRow
import com.stepwise.core.designsystem.component.StepwiseSectionLabel
import com.stepwise.core.designsystem.component.StepwiseSegmentedControl
import com.stepwise.core.designsystem.component.StepwiseTextButton
import com.stepwise.core.designsystem.component.StepwiseTopBarAction
import com.stepwise.core.designsystem.theme.StepwiseDesign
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
    onBack: () -> Unit,
    onGoals: () -> Unit,
    onSearch: () -> Unit,
    onOpenArea: (LifeAreaId) -> Unit = onEditAreaVision,
    viewModel: LifePlanOverviewViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    Scaffold(
        topBar = {
            StepwisePageHeader(
                title = stringResource(R.string.life_plan_goals),
                leading =
                    StepwiseTopBarAction(
                        Icons.AutoMirrored.Filled.ArrowBack,
                        stringResource(R.string.vision_form_back_content_description),
                        onBack,
                    ),
                actions =
                    listOf(
                        StepwiseTopBarAction(Icons.Filled.Search, stringResource(R.string.life_plan_search), onSearch),
                    ),
            )
        },
    ) { padding ->
        Column(Modifier.padding(padding).padding(horizontal = StepwiseDesign.current.gutter)) {
            val goals = stringResource(R.string.life_plan_goals)
            val areas = stringResource(R.string.life_plan_areas_header)
            StepwiseSegmentedControl(
                options = listOf(goals, areas),
                selected = areas,
                optionLabel = { it },
                onSelectedChange = { if (it == goals) onGoals() },
            )
            LifePlanOverviewScreen(
                state = state,
                onEditWholeLifeVision = onEditWholeLifeVision,
                onEditAreaVision = onOpenArea,
                onManageLifeAreas = onManageLifeAreas,
            )
        }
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
    val balances = lifeBalance?.areas?.mapNotNull { balance -> balance.lifeArea?.id?.let { it to balance } }?.toMap()
    val minutes = overview.areas.map { balances?.get(it.lifeArea.id)?.attentionMinutes }
    LazyColumn(modifier = modifier.fillMaxSize()) {
        item { VisionCard(overview.wholeLifeVision?.content, onEditWholeLifeVision) }
        item { AttentionBar(minutes) }
        item {
            StepwiseSectionLabel(
                stringResource(R.string.life_plan_areas_header),
                Modifier.padding(vertical = StepwiseSpacing.small),
            )
        }
        if (overview.areas.isEmpty()) {
            item { Text(stringResource(R.string.life_plan_areas_empty), style = MaterialTheme.typography.bodyMedium) }
        }
        itemsIndexed(overview.areas, key = { _, area -> area.lifeArea.id.value }) { index, area ->
            StepwisePanelRow(first = index == 0, last = index == overview.areas.lastIndex) {
                LifeAreaOverviewCard(
                    area,
                    index,
                    balances?.get(area.lifeArea.id),
                ) { onEditAreaVision(area.lifeArea.id) }
            }
        }
        item {
            StepwiseTextButton(
                stringResource(R.string.life_plan_manage_areas),
                onManageLifeAreas,
                Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
private fun VisionCard(
    content: String?,
    onClick: () -> Unit,
) {
    StepwiseSectionLabel(
        stringResource(R.string.life_plan_vision_header),
        Modifier.padding(top = StepwiseSpacing.medium, bottom = StepwiseSpacing.small),
    )
    Surface(
        modifier = Modifier.fillMaxWidth(),
        onClick = onClick,
        color = StepwiseDesign.current.navy,
        contentColor = StepwiseDesign.current.onNavy,
        shape = MaterialTheme.shapes.large,
    ) {
        Column(Modifier.padding(StepwiseSpacing.medium)) {
            Text(
                text = content?.takeIf { it.isNotBlank() } ?: stringResource(R.string.life_plan_vision_empty),
                style = MaterialTheme.typography.titleLarge,
                maxLines = 4,
                overflow = TextOverflow.Ellipsis,
            )
            Row(Modifier.padding(top = StepwiseSpacing.medium), verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.life_plan_edit_vision), style = MaterialTheme.typography.labelLarge)
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null)
            }
        }
    }
}

@Composable
private fun AttentionBar(minutes: List<Double?>) {
    StepwiseSectionLabel(
        stringResource(R.string.life_plan_time),
        Modifier.padding(top = StepwiseSpacing.large, bottom = StepwiseSpacing.small),
    )
    val hasTime = minutes.any { it != null && it > 0 }
    StepwisePanel(Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(StepwiseSpacing.medium),
            verticalArrangement = Arrangement.spacedBy(StepwiseDesign.current.gap),
        ) {
            if (hasTime) {
                Row(Modifier.fillMaxWidth().height(StepwiseSpacing.medium).clip(CircleShape)) {
                    minutes.forEachIndexed { index, value ->
                        if (value != null && value > 0) {
                            Spacer(
                                Modifier
                                    .weight(value.toFloat())
                                    .height(StepwiseSpacing.medium)
                                    .background(areaColor(index)),
                            )
                        }
                    }
                }
            }
            Text(
                stringResource(if (hasTime) R.string.life_plan_time_note else R.string.life_plan_no_time),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

internal fun areaColor(index: Int) = StepwiseLifeAreaColors[index % StepwiseLifeAreaColors.size]

@Composable
private fun LifeAreaOverviewCard(
    area: LifeAreaOverview,
    index: Int,
    balance: LifeAreaBalance?,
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
        Spacer(Modifier.size(StepwiseDesign.current.gap).background(areaColor(index), CircleShape))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(StepwiseSpacing.extraSmall)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(area.lifeArea.name, modifier = Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                balance?.attentionMinutes?.let {
                    Text(formatDurationMinutes(it.roundToInt()), style = MaterialTheme.typography.labelLarge)
                }
            }
            balance?.executionRate?.let { rate ->
                StepwiseLinearProgressIndicator(progress = (rate / PERCENT_SCALE).toFloat(), color = areaColor(index))
            }
            val execution =
                balance?.executionRate?.let {
                    stringResource(
                        R.string.life_plan_area_execution,
                        it.roundToInt(),
                    )
                }
            val trend =
                balance?.attentionTrendPercent?.let {
                    stringResource(R.string.life_plan_area_attention_trend, it.roundToInt())
                }
            Text(
                listOfNotNull(execution, trend, formatGoalCounts(area.goalCounts)).joinToString(" · "),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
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
