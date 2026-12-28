package com.stepwise.feature.plan

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import com.stepwise.core.designsystem.theme.StepwiseSpacing
import com.stepwise.core.designsystem.theme.StepwiseStatusColors
import com.stepwise.core.model.PlanDay
import com.stepwise.domain.usecase.CompletionTarget
import com.stepwise.domain.usecase.toCompletionTarget
import kotlinx.datetime.LocalDate
import kotlinx.datetime.toJavaLocalDate
import java.time.DayOfWeek
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.time.format.TextStyle
import java.util.Locale

private const val WEEK_LENGTH = 7
private const val MAX_DOTS = 3

@Composable
internal fun PlanMonthGrid(
    days: List<PlanDay>,
    selected: LocalDate,
    today: LocalDate,
    routineMarks: Map<LocalDate, RoutineDayMark> = emptyMap(),
    routineTargets: Map<LocalDate, Set<CompletionTarget>> = emptyMap(),
    onSelect: (LocalDate) -> Unit,
) {
    val locale = LocalConfiguration.current.locales[0]
    val weeks =
        remember(days) {
            val offset =
                days
                    .firstOrNull()
                    ?.date
                    ?.dayOfWeek
                    ?.ordinal ?: 0
            (List<PlanDay?>(offset) { null } + days).chunked(WEEK_LENGTH)
        }
    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .selectableGroup()
                .background(MaterialTheme.colorScheme.surface, MaterialTheme.shapes.large)
                .padding(vertical = StepwiseSpacing.small),
    ) {
        Row(modifier = Modifier.fillMaxWidth()) {
            for (weekday in DayOfWeek.values()) {
                Text(
                    text = weekday.getDisplayName(TextStyle.SHORT, locale),
                    modifier = Modifier.weight(1f).clearAndSetSemantics { },
                    textAlign = TextAlign.Center,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        weeks.forEach { week ->
            CalendarRow(week, selected, today, routineMarks, routineTargets, onSelect, showWeekday = false)
        }
    }
}

@Composable
internal fun PlanWeekStrip(
    days: List<PlanDay>,
    selected: LocalDate,
    today: LocalDate,
    routineMarks: Map<LocalDate, RoutineDayMark> = emptyMap(),
    routineTargets: Map<LocalDate, Set<CompletionTarget>> = emptyMap(),
    onSelect: (LocalDate) -> Unit,
) {
    CalendarRow(
        days,
        selected,
        today,
        routineMarks,
        routineTargets,
        onSelect,
        showWeekday = true,
        modifier = Modifier.selectableGroup(),
    )
}

@Composable
private fun CalendarRow(
    days: List<PlanDay?>,
    selected: LocalDate,
    today: LocalDate,
    routineMarks: Map<LocalDate, RoutineDayMark>,
    routineTargets: Map<LocalDate, Set<CompletionTarget>>,
    onSelect: (LocalDate) -> Unit,
    showWeekday: Boolean,
    modifier: Modifier = Modifier,
) {
    val spacing = if (showWeekday) StepwiseSpacing.extraSmall else StepwiseSpacing.none
    Row(modifier = modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(spacing)) {
        repeat(WEEK_LENGTH) { index ->
            val day = days.getOrNull(index)
            if (day == null) {
                Spacer(modifier = Modifier.weight(1f))
            } else {
                CalendarDay(
                    day = day,
                    selected = day.date == selected,
                    today = day.date == today,
                    showWeekday = showWeekday,
                    routineMark = routineMarks[day.date],
                    routineTargets = routineTargets[day.date].orEmpty(),
                    onSelect = onSelect,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
private fun CalendarDay(
    day: PlanDay,
    selected: Boolean,
    today: Boolean,
    showWeekday: Boolean,
    routineMark: RoutineDayMark?,
    routineTargets: Set<CompletionTarget>,
    onSelect: (LocalDate) -> Unit,
    modifier: Modifier,
) {
    val locale = LocalConfiguration.current.locales[0]
    val formatter = remember(locale) { calendarDateFormatter(locale) }
    val date = day.date.toJavaLocalDate()
    val routineMarkLabel = routineMark?.let { stringResource(it.descriptionRes(), it.count) }
    val description = calendarDayDescription(formatter.format(date), routineMarkLabel)
    val colors = MaterialTheme.colorScheme
    val emphasized = selected || today
    val (background, foreground) = calendarDayColors(colors, selected, today, showWeekday)
    Column(
        modifier =
            modifier
                .heightIn(min = StepwiseSpacing.extraExtraLarge)
                .clip(MaterialTheme.shapes.medium)
                .background(background)
                .selectable(selected = selected, role = Role.Button) { onSelect(day.date) }
                .semantics { contentDescription = description }
                .padding(vertical = StepwiseSpacing.extraSmall),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(StepwiseSpacing.extraSmall, Alignment.CenterVertically),
    ) {
        if (showWeekday) {
            Text(
                text = date.dayOfWeek.getDisplayName(TextStyle.SHORT, locale),
                style = MaterialTheme.typography.labelSmall,
                color = if (emphasized) foreground else colors.onSurfaceVariant,
                modifier = Modifier.clearAndSetSemantics { },
            )
        }
        Text(
            text = date.dayOfMonth.toString(),
            style = if (showWeekday) MaterialTheme.typography.titleLarge else MaterialTheme.typography.titleMedium,
            color = foreground,
            modifier = Modifier.clearAndSetSemantics { },
        )
        val dots = if (showWeekday) colors.onSurfaceVariant else StepwiseStatusColors.success
        // day.items.size double-counted a routine's own steps on top of its routine mark below -
        // routineTargets is the same per-date dedup PlanDayRow already applies to the list under
        // the grid (PlanScreen.kt's `standalone = day.items.filterNot { ... in routineTargets }`).
        val standaloneCount = day.items.count { it.toCompletionTarget() !in routineTargets }
        DensityDots(standaloneCount, if (emphasized) foreground else dots)
        if (routineMark != null) RoutineMarkDot(routineMark, if (emphasized) foreground else null)
    }
}

private fun calendarDayColors(
    colors: ColorScheme,
    selected: Boolean,
    today: Boolean,
    showWeekday: Boolean,
): Pair<Color, Color> {
    val background =
        when {
            selected -> colors.primary
            today -> colors.primaryContainer
            showWeekday -> colors.surface
            else -> Color.Transparent
        }
    val foreground =
        when {
            selected -> colors.onPrimary
            today -> colors.onPrimaryContainer
            else -> colors.onSurface
        }
    return background to foreground
}

private fun calendarDateFormatter(locale: Locale): DateTimeFormatter =
    if (locale.language == Locale.ENGLISH.language) {
        DateTimeFormatter.ofPattern("EEEE, MMMM d, yyyy", locale)
    } else {
        DateTimeFormatter.ofLocalizedDate(FormatStyle.FULL).withLocale(locale)
    }

@Composable
private fun DensityDots(
    count: Int,
    color: Color,
) {
    Row(
        modifier = Modifier.heightIn(min = StepwiseSpacing.extraSmall),
        horizontalArrangement = Arrangement.spacedBy(StepwiseSpacing.extraSmall),
    ) {
        repeat(count.coerceAtMost(MAX_DOTS)) {
            Spacer(modifier = Modifier.size(StepwiseSpacing.extraSmall).background(color, CircleShape))
        }
    }
}
