package com.stepwise.core.designsystem.component

import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.stepwise.core.designsystem.R
import com.stepwise.core.designsystem.theme.StepwiseSpacing

/** Shared by actions and goals. Keep a custom value from an older entry until the user changes it. */
@Composable
fun StepwisePriorityPicker(
    priority: String,
    onSelected: (String) -> Unit,
) {
    val labels =
        mapOf(
            "1" to stringResource(R.string.priority_low),
            "2" to stringResource(R.string.priority_normal),
            "3" to stringResource(R.string.priority_high),
        )
    val items = if (priority.isNotBlank() && priority !in labels) labels.keys + priority else labels.keys
    Text(
        text = stringResource(R.string.priority_label),
        style = MaterialTheme.typography.labelLarge,
        modifier = Modifier.padding(top = StepwiseSpacing.small),
    )
    StepwiseSingleSelectChipRow(
        items = items.toList(),
        selectedId = priority.ifBlank { null },
        itemId = { it },
        itemLabel = { labels[it] ?: it },
        onSelectedChange = { onSelected(it.orEmpty()) },
        noneLabel = stringResource(R.string.priority_none),
        wrap = true,
    )
}
