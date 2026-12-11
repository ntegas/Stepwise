@file:OptIn(ExperimentalMaterial3Api::class)

package com.stepwise.feature.quickadd

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.stepwise.core.designsystem.component.StepwiseOutlinedButton
import com.stepwise.core.designsystem.theme.StepwiseSpacing

/**
 * The global "+" entry point for actions and goals.
 *
 * The sheet opens directly and scrolls inside the available height on compact screens.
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
        QuickAddType.entries.forEach { QuickAddOption(it, onTypeSelected) }
    }
}

@Composable
private fun QuickAddOption(
    type: QuickAddType,
    onTypeSelected: (QuickAddType) -> Unit,
) {
    StepwiseOutlinedButton(
        text = stringResource(type.labelRes()),
        onClick = { onTypeSelected(type) },
        modifier = Modifier.fillMaxWidth().padding(top = StepwiseSpacing.small),
    )
}

private fun QuickAddType.labelRes(): Int =
    when (this) {
        QuickAddType.TASK -> R.string.quickadd_type_task
        QuickAddType.GOAL -> R.string.quickadd_type_goal
        QuickAddType.ROUTINE -> R.string.quickadd_type_routine
    }
