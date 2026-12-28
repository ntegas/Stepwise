package com.stepwise.feature.plan

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import com.stepwise.core.designsystem.theme.StepwiseSpacing
import com.stepwise.core.model.PlanDay
import kotlinx.datetime.LocalDate
import java.time.Month
import java.time.format.TextStyle

@Composable
internal fun PlanYear(
    days: List<PlanDay>,
    today: LocalDate,
    onSelect: (LocalDate) -> Unit,
) {
    val year = days.firstOrNull()?.date?.year ?: today.year
    val locale = LocalConfiguration.current.locales[0]
    val counts = days.groupingBy { it.date.monthNumber }.fold(0) { count, day -> count + day.items.size }
    val largestCount = counts.values.maxOrNull()?.coerceAtLeast(1) ?: 1

    Column(verticalArrangement = Arrangement.spacedBy(StepwiseSpacing.extraSmall)) {
        Month.values().forEach { month ->
            val date = LocalDate(year, month.value, 1)
            val count = counts[month.value] ?: 0
            YearMonthBar(
                name = month.getDisplayName(TextStyle.FULL_STANDALONE, locale),
                count = count,
                fraction = count.toFloat() / largestCount,
                current = date.year == today.year && date.monthNumber == today.monthNumber,
                onClick = { onSelect(date) },
            )
        }
    }
}

@Composable
private fun YearMonthBar(
    name: String,
    count: Int,
    fraction: Float,
    current: Boolean,
    onClick: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Surface(
        onClick = onClick,
        modifier =
            Modifier.fillMaxWidth().heightIn(min = StepwiseSpacing.extraExtraLarge).semantics {
                contentDescription = name
                stateDescription = count.toString()
            },
        shape = MaterialTheme.shapes.small,
        color = if (current) colors.primaryContainer else colors.surface,
        contentColor = if (current) colors.onPrimaryContainer else colors.onSurface,
    ) {
        Column(
            modifier = Modifier.padding(horizontal = StepwiseSpacing.small, vertical = StepwiseSpacing.extraSmall),
            verticalArrangement = Arrangement.Center,
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(StepwiseSpacing.small),
            ) {
                Text(name, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                Text(count.toString(), style = MaterialTheme.typography.labelLarge)
            }
            Box(
                modifier =
                    Modifier
                        .padding(top = StepwiseSpacing.extraSmall)
                        .fillMaxWidth()
                        .height(StepwiseSpacing.extraSmall)
                        .background(colors.outlineVariant, CircleShape),
            ) {
                if (fraction > 0f) {
                    Box(
                        modifier =
                            Modifier
                                .fillMaxWidth(fraction)
                                .height(StepwiseSpacing.extraSmall)
                                .background(colors.primary, CircleShape),
                    )
                }
            }
        }
    }
}
