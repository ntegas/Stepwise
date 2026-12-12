package com.stepwise.feature.progress

import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.stepwise.core.designsystem.component.StepwiseLinearProgressIndicator
import com.stepwise.core.designsystem.theme.StepwiseSpacing

private const val FULL_PERCENT = 100.0

@Composable
internal fun ProgressMeter(percent: Double?) {
    if (percent == null) return
    StepwiseLinearProgressIndicator(
        progress = (percent / FULL_PERCENT).toFloat(),
        modifier = Modifier.padding(top = StepwiseSpacing.small),
    )
}
