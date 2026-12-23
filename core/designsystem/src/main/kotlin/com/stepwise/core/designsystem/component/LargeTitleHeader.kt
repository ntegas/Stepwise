package com.stepwise.core.designsystem.component

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

@Composable
fun StepwiseLargeTitleHeader(
    title: String,
    modifier: Modifier = Modifier,
    leadingAction: StepwiseTopBarAction? = null,
    trailingActions: List<StepwiseTopBarAction> = emptyList(),
) {
    StepwisePageHeader(title, modifier, leading = leadingAction, actions = trailingActions)
}
