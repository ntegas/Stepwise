package com.stepwise.core.designsystem.component

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.stepwise.core.designsystem.theme.StepwiseDesign

@Composable
fun StepwiseCard(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    StepwisePanel(modifier) {
        Column(Modifier.padding(StepwiseDesign.current.gutter), content = content)
    }
}
