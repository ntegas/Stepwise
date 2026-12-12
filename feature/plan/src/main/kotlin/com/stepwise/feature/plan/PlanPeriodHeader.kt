package com.stepwise.feature.plan

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowLeft
import androidx.compose.material.icons.filled.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.stepwise.core.common.toDisplayString
import com.stepwise.core.designsystem.component.StepwiseSegmentedControl
import com.stepwise.core.designsystem.component.StepwiseTextButton
import com.stepwise.core.designsystem.theme.StepwiseSpacing
import com.stepwise.core.model.PlanAgenda

@Composable
internal fun PlanPeriodHeader(
    month: Boolean,
    onMonthChange: (Boolean) -> Unit,
    onPreviousWeek: () -> Unit,
    onNextWeek: () -> Unit,
    onJumpToToday: () -> Unit,
) {
    val weekLabel = stringResource(R.string.plan_week)
    val monthLabel = stringResource(R.string.plan_month)
    StepwiseSegmentedControl(
        options = listOf(false, true),
        selected = month,
        optionLabel = { if (it) monthLabel else weekLabel },
        onSelectedChange = onMonthChange,
        modifier = Modifier.padding(horizontal = StepwiseSpacing.medium),
    )
    if (!month) {
        WeekHeader(
            onPreviousWeek = onPreviousWeek,
            onNextWeek = onNextWeek,
            onJumpToToday = onJumpToToday,
        )
    }
}

@Composable
internal fun WeekRange(agenda: PlanAgenda) {
    Text(
        text = "${agenda.range.start.toDisplayString()} – ${agenda.range.endInclusive.toDisplayString()}",
        style = MaterialTheme.typography.titleMedium,
    )
}

@Composable
private fun WeekHeader(
    onPreviousWeek: () -> Unit,
    onNextWeek: () -> Unit,
    onJumpToToday: () -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(horizontal = StepwiseSpacing.medium),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onPreviousWeek) {
                Icon(
                    imageVector = Icons.Filled.KeyboardArrowLeft,
                    contentDescription = stringResource(R.string.plan_previous_week_content_description),
                )
            }
            StepwiseTextButton(text = stringResource(R.string.plan_jump_to_today), onClick = onJumpToToday)
            IconButton(onClick = onNextWeek) {
                Icon(
                    imageVector = Icons.Filled.KeyboardArrowRight,
                    contentDescription = stringResource(R.string.plan_next_week_content_description),
                )
            }
        }
    }
}
