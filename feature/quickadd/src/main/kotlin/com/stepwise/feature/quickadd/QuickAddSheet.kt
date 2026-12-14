package com.stepwise.feature.quickadd

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import com.stepwise.core.designsystem.component.StepwiseBottomSheet
import com.stepwise.core.designsystem.component.StepwiseCard
import com.stepwise.core.designsystem.theme.StepwiseIconSize
import com.stepwise.core.designsystem.theme.StepwiseSpacing

/**
 * The global "+" entry point for actions and goals.
 *
 * The sheet opens directly and scrolls inside the available height on compact screens.
 *
 * Keep the two owner-approved choices. Phrase confirmation belongs to the Action form.
 */
@Composable
fun QuickAddSheet(
    onTypeSelected: (QuickAddType) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    StepwiseBottomSheet(
        onDismiss = onDismiss,
        expanded = true,
        modifier = modifier,
    ) {
        QuickAddOptions(onTypeSelected = onTypeSelected)
    }
}

@Composable
private fun QuickAddOptions(onTypeSelected: (QuickAddType) -> Unit) {
    Column(modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState())) {
        Text(text = stringResource(R.string.quickadd_title), style = MaterialTheme.typography.titleLarge)
        Row(
            modifier = Modifier.fillMaxWidth().padding(top = StepwiseSpacing.medium),
            horizontalArrangement = Arrangement.spacedBy(StepwiseSpacing.small),
        ) {
            QuickAddType.entries.forEach { type ->
                QuickAddTile(type = type, onTypeSelected = onTypeSelected, modifier = Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun QuickAddTile(
    type: QuickAddType,
    onTypeSelected: (QuickAddType) -> Unit,
    modifier: Modifier = Modifier,
) {
    val accent =
        if (type ==
            QuickAddType.TASK
        ) {
            MaterialTheme.colorScheme.primary
        } else {
            MaterialTheme.colorScheme.secondary
        }
    StepwiseCard(modifier = modifier.clickable { onTypeSelected(type) }) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(StepwiseSpacing.small),
        ) {
            Box(
                modifier =
                    Modifier
                        .size(StepwiseIconSize.extraLarge)
                        .background(accent.copy(alpha = 0.12f), MaterialTheme.shapes.medium),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = type.icon(),
                    contentDescription = null,
                    tint = accent,
                )
            }
            Text(text = stringResource(type.labelRes()), style = MaterialTheme.typography.titleMedium)
        }
    }
}

private fun QuickAddType.labelRes(): Int =
    when (this) {
        QuickAddType.TASK -> R.string.quickadd_type_task
        QuickAddType.GOAL -> R.string.quickadd_type_goal
    }

private fun QuickAddType.icon(): ImageVector =
    when (this) {
        QuickAddType.TASK -> Icons.Filled.CheckCircle
        QuickAddType.GOAL -> Icons.Filled.Star
    }
