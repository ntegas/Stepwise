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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.stepwise.core.designsystem.component.StepwiseOutlinedButton
import com.stepwise.core.designsystem.component.StepwiseTextButton
import com.stepwise.core.designsystem.theme.StepwiseSpacing

/**
 * The global "+" entry point (`/PRODUCT_CANON.md` §36). Action and Goal are shown first.
 * Additional forms still use the existing [onTypeSelected] navigation contract.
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
    var showMore by rememberSaveable { mutableStateOf(false) }
    Column(modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(StepwiseSpacing.medium)) {
        Text(text = stringResource(R.string.quickadd_title), style = MaterialTheme.typography.titleMedium)
        primaryTypes.forEach { QuickAddOption(it, onTypeSelected) }
        val toggleLabel = if (showMore) R.string.quickadd_hide_options else R.string.quickadd_more_options
        StepwiseTextButton(
            text = stringResource(toggleLabel),
            onClick = { showMore = !showMore },
            modifier = Modifier.fillMaxWidth().padding(top = StepwiseSpacing.small),
        )
        if (showMore) {
            QuickAddType.entries.filterNot { it in primaryTypes }.forEach { QuickAddOption(it, onTypeSelected) }
        }
    }
}

private val primaryTypes = setOf(QuickAddType.TASK, QuickAddType.GOAL)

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
        QuickAddType.ACTIVITY -> R.string.quickadd_type_activity
        QuickAddType.HABIT -> R.string.quickadd_type_habit
        QuickAddType.PROJECT -> R.string.quickadd_type_project
        QuickAddType.ROUTINE -> R.string.quickadd_type_routine
    }
