package com.stepwise.feature.goals

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.stepwise.core.common.toDisplayString
import com.stepwise.core.designsystem.component.StepwiseCard
import com.stepwise.core.designsystem.component.StepwiseLinearProgressIndicator
import com.stepwise.core.designsystem.component.StepwiseTextButton
import com.stepwise.core.designsystem.theme.StepwiseSpacing
import com.stepwise.core.model.ExecutableKind
import com.stepwise.core.model.GoalId
import com.stepwise.domain.usecase.GoalSource
import kotlinx.datetime.LocalDate

data class GoalSourceLinks(
    val open: (GoalSource) -> Unit,
    val history: (GoalSource) -> Unit,
    val addTask: (GoalId) -> Unit,
)

@Composable
internal fun GoalSourcesSection(
    state: GoalDetailUiState.Content,
    links: GoalSourceLinks,
) {
    val data = state.sources ?: return
    if (data.weeks.isNotEmpty()) WeeklySessions(data.weeks)
    Column(
        modifier = Modifier.fillMaxWidth().padding(top = StepwiseSpacing.medium),
        verticalArrangement = Arrangement.spacedBy(StepwiseSpacing.small),
    ) {
        Text(stringResource(R.string.goal_sources), style = MaterialTheme.typography.titleLarge)
        data.rows.forEach { row ->
            StepwiseCard(Modifier.fillMaxWidth().clickable { links.open(row) }) {
                Text(row.title, style = MaterialTheme.typography.titleMedium)
                val label =
                    when (row.kind) {
                        ExecutableKind.ACTIVITY -> R.string.goal_source_activity
                        ExecutableKind.HABIT -> R.string.goal_source_habit
                        ExecutableKind.TASK -> R.string.goal_source_task
                    }
                Text(stringResource(label), style = MaterialTheme.typography.bodySmall)
                if (row.kind != ExecutableKind.TASK) {
                    StepwiseTextButton(stringResource(R.string.goal_source_history), { links.history(row) })
                }
            }
        }
        if (state.goal.status == com.stepwise.core.model.LifecycleStatus.ACTIVE) {
            StepwiseTextButton(stringResource(R.string.goal_source_add), { links.addTask(state.goal.id) })
        }
    }
}

@Composable
private fun WeeklySessions(weeks: List<Pair<LocalDate, Int>>) {
    val peak = weeks.maxOf { it.second }.coerceAtLeast(1)
    StepwiseCard(Modifier.fillMaxWidth().padding(top = StepwiseSpacing.small)) {
        Text(stringResource(R.string.goal_weekly_sessions), style = MaterialTheme.typography.titleMedium)
        Text(stringResource(R.string.goal_weekly_explanation), style = MaterialTheme.typography.bodySmall)
        for ((start, count) in weeks) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(top = StepwiseSpacing.small),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(StepwiseSpacing.small),
            ) {
                Text(
                    start.toDisplayString(),
                    modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.labelMedium,
                )
                StepwiseLinearProgressIndicator(progress = count.toFloat() / peak, modifier = Modifier.weight(1f))
                Text(count.toString(), style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}
