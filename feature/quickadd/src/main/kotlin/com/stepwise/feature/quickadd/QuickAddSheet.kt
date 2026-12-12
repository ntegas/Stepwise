@file:OptIn(ExperimentalMaterial3Api::class)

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
import androidx.compose.material.icons.filled.List
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import com.stepwise.core.designsystem.component.StepwiseCard
import com.stepwise.core.designsystem.theme.StepwiseIconSize
import com.stepwise.core.designsystem.theme.StepwiseSpacing

/**
 * The global "+" entry point for actions and goals.
 *
 * The sheet opens directly and scrolls inside the available height on compact screens.
 *
 * FB-D07 scoping found the mockup's full feature (free-text natural-language parsing with
 * confirm chips, and a 6-type grid adding Session/Habit/Activity/Project) each reopen an
 * open owner question - DESIGN_HANDOFF.md §7's still-unresolved NL-parser sequencing, and
 * an explicit owner ruling (PROJECT_STATE.md) keeping QuickAddType at TASK/GOAL-only to
 * match check-offline-launch.sh's own assertions. Neither is touched here. This slice is
 * the mockup's manual-picker visual shape only (icon-tile grid instead of a vertical
 * outlined-button stack) applied to the existing 2-type set - a 1:1 restyle, zero type-set
 * or domain change.
 */
@Composable
fun QuickAddSheet(
    onTypeSelected: (QuickAddType) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        modifier = modifier,
    ) {
        QuickAddOptions(onTypeSelected = onTypeSelected)
    }
}

@Composable
private fun QuickAddOptions(onTypeSelected: (QuickAddType) -> Unit) {
    Column(modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(StepwiseSpacing.medium)) {
        Text(text = stringResource(R.string.quickadd_title), style = MaterialTheme.typography.titleMedium)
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
                        .background(MaterialTheme.colorScheme.primary, MaterialTheme.shapes.medium),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = type.icon(),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimary,
                )
            }
            Text(text = stringResource(type.labelRes()), style = MaterialTheme.typography.labelLarge)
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
        QuickAddType.GOAL -> Icons.Filled.List
    }
