@file:OptIn(ExperimentalMaterial3Api::class)

package com.stepwise.feature.progress

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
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
import com.stepwise.core.designsystem.component.StepwiseCard
import com.stepwise.core.designsystem.component.StepwiseErrorState
import com.stepwise.core.designsystem.component.StepwiseLinearProgressIndicator
import com.stepwise.core.designsystem.component.StepwiseLoadingState
import com.stepwise.core.designsystem.component.StepwiseTopBar
import com.stepwise.core.designsystem.component.StepwiseTopBarAction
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
        StepwiseTopBar(
            title = stringResource(R.string.personal_history),
            navigationAction =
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
        item(key = "skills") { SkillSection(skills) }
        item { Text(stringResource(R.string.personal_recorded), style = MaterialTheme.typography.bodyMedium) }
        if (years.isEmpty()) {
            item { Text(stringResource(R.string.progress_lifetime_hours_empty)) }
        }
        years.forEach { (year, rows) ->
            val total = rows.sumOf { it.totalMinutes }
            item(key = year) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.primary,
                ) {
                    Column(modifier = Modifier.padding(StepwiseSpacing.medium)) {
                        Text(year.toString(), style = MaterialTheme.typography.labelLarge)
                        Text(
                            formatDurationMinutes(total.roundToInt()),
                            style = MaterialTheme.typography.headlineLarge.copy(fontFeatureSettings = "tnum"),
                        )
                    }
                }
            }
            items(rows.size, key = { "$year-${rows[it].sourceId}" }) { index ->
                val row = rows[index]
                StepwiseCard(Modifier.fillMaxWidth().clickable { onOpenActivity(row.sourceId) }) {
                    Column(verticalArrangement = Arrangement.spacedBy(StepwiseSpacing.small)) {
                        Text(row.title, style = MaterialTheme.typography.titleMedium)
                        Text(
                            formatDurationMinutes(row.totalMinutes.roundToInt()),
                            color = MaterialTheme.colorScheme.primary,
                        )
                        if (total > 0) StepwiseLinearProgressIndicator((row.totalMinutes / total).toFloat())
                    }
                }
            }
        }
    }
}
