@file:OptIn(ExperimentalMaterial3Api::class)

package com.stepwise.feature.progress

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.stepwise.core.common.formatDurationMinutes
import com.stepwise.core.designsystem.component.StepwiseErrorState
import com.stepwise.core.designsystem.component.StepwiseLoadingState
import com.stepwise.core.designsystem.component.StepwisePageHeader
import com.stepwise.core.designsystem.component.StepwiseTopBarAction
import com.stepwise.core.designsystem.theme.StepwiseDesign
import com.stepwise.core.designsystem.theme.StepwiseSpacing
import kotlin.math.roundToInt

@Composable
fun PersonalHistoryRoute(
    onBack: () -> Unit,
    onOpenActivity: (String) -> Unit,
    viewModel: PersonalHistoryViewModel = hiltViewModel(),
    skills: SkillViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        viewModel.refresh()
        skills.refresh()
    }
    Scaffold(topBar = {
        StepwisePageHeader(
            title = stringResource(R.string.personal_history),
            leading =
                StepwiseTopBarAction(
                    Icons.AutoMirrored.Filled.ArrowBack,
                    stringResource(R.string.history_back_content_description),
                    onBack,
                ),
        )
    }) { padding ->
        val body = Modifier.fillMaxSize().padding(padding)
        when (val result = state) {
            PersonalHistoryState.Loading -> StepwiseLoadingState(body)
            PersonalHistoryState.Error ->
                StepwiseErrorState(
                    message = stringResource(R.string.history_error_generic),
                    modifier = body,
                    retryLabel = stringResource(R.string.week_retry),
                    onRetry = viewModel::refresh,
                )
            is PersonalHistoryState.Content -> PracticeYears(result.years, onOpenActivity, body, skills)
        }
    }
}

@Composable
private fun PracticeYears(
    years: Map<Int, List<LifetimeHoursRow>>,
    onOpenActivity: (String) -> Unit,
    modifier: Modifier,
    skills: SkillViewModel,
) {
    LazyColumn(
        modifier = modifier.padding(horizontal = StepwiseSpacing.medium),
        verticalArrangement = Arrangement.spacedBy(StepwiseSpacing.small),
    ) {
        item {
            Text(
                stringResource(R.string.personal_recorded),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(bottom = StepwiseSpacing.small),
            )
        }
        val ordered = years.keys.sortedDescending()
        if (ordered.isEmpty()) {
            item { Text(stringResource(R.string.progress_lifetime_hours_empty)) }
        } else {
            val current = ordered.first()
            item(key = current) { PracticeYear(current, years.getValue(current), onOpenActivity) }
        }
        item(key = "skills") { SkillSection(skills) }
        ordered.drop(1).forEach { year ->
            item(key = year) { PracticeYear(year, years.getValue(year), onOpenActivity) }
        }
    }
}

@Composable
private fun PracticeYear(
    year: Int,
    rows: List<LifetimeHoursRow>,
    open: (String) -> Unit,
) {
    val total = formatDurationMinutes(rows.sumOf { it.totalMinutes }.roundToInt())
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = StepwiseDesign.current.navy,
        contentColor = StepwiseDesign.current.onNavy,
    ) {
        Column(
            modifier = Modifier.padding(StepwiseSpacing.medium),
            verticalArrangement = Arrangement.spacedBy(StepwiseSpacing.medium),
        ) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(year.toString(), style = MaterialTheme.typography.titleMedium)
                Text(total, style = MaterialTheme.typography.titleMedium)
            }
            rows.chunked(2).forEach { pair ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(StepwiseSpacing.medium)) {
                    pair.forEach { row ->
                        Column(
                            modifier =
                                Modifier
                                    .weight(1f)
                                    .heightIn(min = StepwiseSpacing.extraExtraLarge)
                                    .clickable { open(row.sourceId) },
                        ) {
                            Text(
                                formatDurationMinutes(row.totalMinutes.roundToInt()),
                                style = MaterialTheme.typography.headlineMedium.copy(fontFeatureSettings = "tnum"),
                            )
                            Text(row.title, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            }
        }
    }
}
