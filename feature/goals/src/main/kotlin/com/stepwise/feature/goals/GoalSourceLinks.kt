package com.stepwise.feature.goals

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import com.stepwise.core.common.toDisplayString
import com.stepwise.core.designsystem.component.StepwiseButton
import com.stepwise.core.designsystem.component.StepwiseCard
import com.stepwise.core.designsystem.component.StepwiseLinearProgressIndicator
import com.stepwise.core.designsystem.component.StepwiseOutlinedButton
import com.stepwise.core.designsystem.component.StepwisePanelRow
import com.stepwise.core.designsystem.component.StepwiseSectionLabel
import com.stepwise.core.designsystem.component.StepwiseTextButton
import com.stepwise.core.designsystem.theme.StepwiseSpacing
import com.stepwise.core.designsystem.theme.StepwiseStatusColors
import com.stepwise.core.model.ExecutableKind
import com.stepwise.core.model.GoalId
import com.stepwise.core.model.LifecycleStatus
import com.stepwise.domain.usecase.GoalSource
import kotlinx.datetime.LocalDate
import kotlinx.datetime.toJavaLocalDate
import java.time.format.DateTimeFormatter

data class GoalSourceLinks(
    val open: (GoalSource) -> Unit,
    val history: (GoalSource) -> Unit,
    val addTask: (GoalId) -> Unit,
)

// Lives beside GoalSourceLinks rather than in GoalDetailScreen.kt (detekt TooManyFunctions) -
// the primary "+Добавить дело" button it renders is this file's own type's callback; the
// NAVIGATION_FIX_PROMPTS.md Block 3 "link existing" button sits next to it, never replacing it.
@Composable
internal fun GoalDetailBottomBar(
    state: GoalDetailUiState,
    links: GoalSourceLinks?,
    onLinkExistingClick: () -> Unit,
) {
    val active = (state as? GoalDetailUiState.Content)?.takeIf { it.goal.status == LifecycleStatus.ACTIVE }
    if (active?.sources == null || links == null) return
    Column(
        modifier = Modifier.fillMaxWidth().navigationBarsPadding().padding(StepwiseSpacing.medium),
        verticalArrangement = Arrangement.spacedBy(StepwiseSpacing.small),
    ) {
        StepwiseButton(
            text = stringResource(R.string.goal_source_add),
            onClick = { links.addTask(active.goal.id) },
            modifier = Modifier.fillMaxWidth(),
        )
        StepwiseOutlinedButton(
            text = stringResource(R.string.goal_link_existing_action),
            onClick = onLinkExistingClick,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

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
        if (data.rows.isNotEmpty()) StepwiseSectionLabel(stringResource(R.string.goal_sources))
        Column {
            data.rows.forEachIndexed { index, row ->
                StepwisePanelRow(
                    first = index == 0,
                    last = index == data.rows.lastIndex,
                    modifier = Modifier.fillMaxWidth().clickable { links.open(row) },
                ) {
                    Column(modifier = Modifier.padding(StepwiseSpacing.medium)) {
                        Text(row.title, style = MaterialTheme.typography.titleMedium)
                        val label =
                            when (row.kind) {
                                ExecutableKind.ACTIVITY -> R.string.goal_source_activity
                                ExecutableKind.HABIT -> R.string.goal_source_habit
                                ExecutableKind.TASK -> R.string.goal_source_task
                            }
                        Text(
                            stringResource(label),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        if (row.kind != ExecutableKind.TASK) {
                            StepwiseTextButton(stringResource(R.string.goal_source_history), { links.history(row) })
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun WeeklySessions(weeks: List<Pair<LocalDate, Int>>) {
    val peak = weeks.maxOf { it.second }.coerceAtLeast(1)
    StepwiseSectionLabel(
        stringResource(R.string.goal_weekly_sessions),
        Modifier.padding(top = StepwiseSpacing.medium, bottom = StepwiseSpacing.small),
    )
    StepwiseCard(Modifier.fillMaxWidth()) {
        Text(
            stringResource(R.string.goal_weekly_explanation),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        BoxWithConstraints(Modifier.fillMaxWidth().padding(top = StepwiseSpacing.small)) {
            val minWidth = StepwiseSpacing.extraExtraLarge * weeks.size * LocalDensity.current.fontScale
            if (maxWidth < minWidth) CompactSessions(weeks, peak) else WeeklyBars(weeks, peak)
        }
    }
}

@Composable
private fun WeeklyBars(
    weeks: List<Pair<LocalDate, Int>>,
    peak: Int,
) {
    val formatter = DateTimeFormatter.ofPattern("d MMM", LocalConfiguration.current.locales[0])
    val success = StepwiseStatusColors.success
    Row(horizontalArrangement = Arrangement.spacedBy(StepwiseSpacing.small)) {
        for ((start, count) in weeks) {
            val fill = if (start == weeks.last().first) success else success.copy(alpha = PREVIOUS_WEEK_OPACITY)
            Column(
                modifier = Modifier.weight(1f),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(StepwiseSpacing.extraSmall),
            ) {
                Column(
                    modifier = Modifier.height(StepwiseSpacing.extraExtraLarge + StepwiseSpacing.large),
                    verticalArrangement = Arrangement.Bottom,
                ) {
                    Spacer(
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .fillMaxHeight(count.toFloat() / peak)
                                .background(fill, MaterialTheme.shapes.small),
                    )
                }
                Text(
                    start.toJavaLocalDate().format(formatter),
                    modifier = Modifier.clearAndSetSemantics { contentDescription = start.toDisplayString() },
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(count.toString(), style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}

private const val PREVIOUS_WEEK_OPACITY = 0.4f

@Composable
private fun CompactSessions(
    weeks: List<Pair<LocalDate, Int>>,
    peak: Int,
) {
    Column {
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
