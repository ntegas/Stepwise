package com.stepwise.core.designsystem.component

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CornerSize
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.stepwise.core.designsystem.theme.StepwiseSpacing

/**
 * DESIGN_HANDOFF.md §3's action sheet (a row's "⋯" menu, reschedule, edit session, Quick Add) -
 * the one wrapper every feature module builds its own bottom sheet on, rather than each calling
 * `ModalBottomSheet` with its own padding/dismiss handling (DEVELOPMENT_PROTOCOL.md rule 20).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StepwiseBottomSheet(
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    expanded: Boolean = false,
    content: @Composable () -> Unit,
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = expanded),
        modifier = modifier,
        containerColor = MaterialTheme.colorScheme.background,
        shape = MaterialTheme.shapes.extraLarge.copy(bottomStart = CornerSize(0), bottomEnd = CornerSize(0)),
    ) {
        Column(modifier = Modifier.padding(StepwiseSpacing.medium)) {
            content()
        }
    }
}
