package com.stepwise.feature.plan

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.style.TextAlign
import com.stepwise.core.common.toDisplayString
import com.stepwise.core.designsystem.component.StepwiseSegmentedControl
import com.stepwise.core.designsystem.component.StepwiseTextButton
import com.stepwise.core.designsystem.theme.StepwiseSpacing
import com.stepwise.domain.usecase.CompletionTarget
import kotlinx.datetime.LocalDate
import kotlinx.datetime.toJavaLocalDate
import java.time.format.DateTimeFormatter

@Composable
internal fun PlanPeriodHeader(
    window: PlanWindow,
    onWindow: (PlanWindow) -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onJumpToToday: (() -> Unit)?,
) {
    val labels =
        mapOf(
            PlanPeriod.DAY to stringResource(R.string.plan_day),
            PlanPeriod.WEEK to stringResource(R.string.plan_week),
            PlanPeriod.MONTH to stringResource(R.string.plan_month),
            PlanPeriod.YEAR to stringResource(R.string.plan_year),
        )
    Column(modifier = Modifier.fillMaxWidth().padding(horizontal = StepwiseSpacing.medium)) {
        StepwiseSegmentedControl(
            options = PlanPeriod.entries,
            selected = window.period,
            optionLabel = labels::getValue,
            onSelectedChange = { onWindow(window.copy(period = it)) },
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val (previous, next) = window.period.navigationLabels()
            val colors =
                IconButtonDefaults.filledIconButtonColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                    contentColor = MaterialTheme.colorScheme.primary,
                )
            IconButton(onClick = onPrevious, colors = colors) {
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, stringResource(previous))
            }
            Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.Center) {
                CalendarHeading(window)
            }
            if (onJumpToToday != null) {
                IconButton(onClick = onJumpToToday, colors = colors) {
                    Icon(Icons.Filled.DateRange, stringResource(R.string.plan_jump_to_today))
                }
            }
            IconButton(onClick = onNext, colors = colors) {
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, stringResource(next))
            }
        }
    }
}

private fun PlanPeriod.navigationLabels(): Pair<Int, Int> =
    when (this) {
        PlanPeriod.DAY -> R.string.plan_previous_day to R.string.plan_next_day
        PlanPeriod.WEEK ->
            R.string.plan_previous_week_content_description to
                R.string.plan_next_week_content_description
        PlanPeriod.MONTH -> R.string.plan_previous_month to R.string.plan_next_month
        PlanPeriod.YEAR -> R.string.plan_previous_year to R.string.plan_next_year
    }

@Composable
internal fun CalendarOverview(
    state: PlanUiState.Content,
    onWindow: (PlanWindow) -> Unit,
    routineMarks: Map<LocalDate, RoutineDayMark> = emptyMap(),
    routineTargets: Map<LocalDate, Set<CompletionTarget>> = emptyMap(),
) {
    val window = state.window
    val days = state.agenda.days
    Column {
        when (window.period) {
            PlanPeriod.DAY -> Unit
            PlanPeriod.WEEK ->
                PlanWeekStrip(
                    days,
                    window.date,
                    state.today,
                    routineMarks,
                    routineTargets,
                ) { onWindow(PlanWindow(it, PlanPeriod.DAY)) }
            PlanPeriod.MONTH ->
                PlanMonthGrid(
                    days,
                    window.date,
                    state.today,
                    routineMarks,
                    routineTargets,
                ) { onWindow(window.copy(date = it)) }
            // Markers stay WEEK/MONTH-only (owner decision) - PlanWindow.range for YEAR is
            // startOfYear()..endOfYear() (~365 dates), so a year view would multiply the same
            // per-date routine load this task measured on a month by ~12x for no visible payoff
            // (PlanYear below renders no per-day routine UI at all).
            PlanPeriod.YEAR -> PlanYear(days, state.today) { onWindow(PlanWindow(it, PlanPeriod.MONTH)) }
        }
    }
}

@Composable
internal fun CalendarHeading(window: PlanWindow) {
    val range = window.range
    val title =
        when (window.period) {
            PlanPeriod.DAY -> window.date.toDisplayString()
            PlanPeriod.WEEK -> "${range.start.toDisplayString()} – ${range.endInclusive.toDisplayString()}"
            PlanPeriod.MONTH ->
                window.date.toJavaLocalDate().format(
                    DateTimeFormatter.ofPattern("LLLL yyyy", LocalConfiguration.current.locales[0]),
                )
            PlanPeriod.YEAR -> stringResource(R.string.plan_year_summary, window.date.year.toString())
        }
    val compact =
        if (window.period == PlanPeriod.WEEK) {
            val locale = LocalConfiguration.current.locales[0]
            val start = range.start.toJavaLocalDate()
            val end = range.endInclusive.toJavaLocalDate()
            val left = start.format(DateTimeFormatter.ofPattern(if (start.month == end.month) "d" else "d MMM", locale))
            val right = end.format(DateTimeFormatter.ofPattern("d MMM yyyy", locale))
            "$left – $right"
        } else {
            title
        }
    Text(
        compact,
        textAlign = TextAlign.Center,
        style = MaterialTheme.typography.titleMedium,
        modifier =
            Modifier
                .padding(
                    vertical = StepwiseSpacing.small,
                ).clearAndSetSemantics { contentDescription = title },
    )
}

@Composable
internal fun PlanDayHeading(
    label: String,
    jumpToToday: (() -> Unit)?,
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(top = StepwiseSpacing.small),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.titleLarge,
            modifier = Modifier.weight(1f).padding(vertical = StepwiseSpacing.small),
        )
        if (jumpToToday != null) {
            StepwiseTextButton(stringResource(R.string.plan_jump_to_today), jumpToToday)
        }
    }
}
