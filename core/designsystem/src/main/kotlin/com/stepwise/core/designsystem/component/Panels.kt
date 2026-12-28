package com.stepwise.core.designsystem.component

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CornerSize
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.stepwise.core.designsystem.theme.StepwiseDesign

@Composable
fun StepwisePanel(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    Surface(modifier, shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surfaceContainerLow) {
        Column(content = content)
    }
}

@Composable
fun StepwisePanelRow(
    first: Boolean,
    last: Boolean,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    val shape = MaterialTheme.shapes.large
    val flat = CornerSize(0.dp)
    val top = if (first) shape.topStart else flat
    val bottom = if (last) shape.bottomStart else flat
    Surface(
        modifier.fillMaxWidth(),
        shape = shape.copy(top, top, bottom, bottom),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column {
            content()
            if (!last) StepwiseDivider()
        }
    }
}

@Composable
fun StepwiseDivider() {
    HorizontalDivider(
        Modifier.padding(start = StepwiseDesign.current.gutter),
        color = MaterialTheme.colorScheme.outlineVariant,
    )
}

@Composable
fun StepwiseSectionLabel(
    text: String,
    modifier: Modifier = Modifier,
) {
    Text(
        text.uppercase(),
        modifier.semantics { contentDescription = text },
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
fun StepwiseMetric(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
) {
    StepwisePanel(modifier) {
        Column(Modifier.padding(StepwiseDesign.current.rowPadding)) {
            Text(
                label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(value, style = MaterialTheme.typography.headlineSmall)
        }
    }
}

@Composable
fun StepwiseTile(
    icon: ImageVector,
    tint: Color,
    modifier: Modifier = Modifier,
) {
    Surface(modifier.size(StepwiseDesign.current.rhythm.tile), shape = MaterialTheme.shapes.small, color = tint) {
        Box(contentAlignment = Alignment.Center) {
            Icon(icon, null, tint = Color.White)
        }
    }
}
