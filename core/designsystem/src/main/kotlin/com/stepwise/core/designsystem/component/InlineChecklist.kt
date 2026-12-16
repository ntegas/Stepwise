package com.stepwise.core.designsystem.component

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.stepwise.core.designsystem.R
import com.stepwise.core.designsystem.theme.StepwiseSpacing

@Composable
fun StepwiseChecklistToggle(
    title: String,
    expanded: Boolean,
    onClick: () -> Unit,
) {
    val label = if (expanded) R.string.inline_checklist_hide else R.string.inline_checklist_show
    IconButton(onClick = onClick) {
        Icon(
            imageVector = if (expanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
            contentDescription = stringResource(label, title),
        )
    }
}

@Composable
fun StepwiseChecklistMark(
    title: String,
    checked: Boolean,
    enabled: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    val label = stringResource(R.string.inline_checklist_mark, title)
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .heightIn(min = StepwiseSpacing.extraExtraLarge)
                .semantics(mergeDescendants = true) { contentDescription = label }
                .toggleable(checked, enabled = enabled, role = Role.Checkbox, onValueChange = onCheckedChange)
                .padding(horizontal = StepwiseSpacing.medium, vertical = StepwiseSpacing.small),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Checkbox(checked = checked, onCheckedChange = null, enabled = enabled)
        Text(
            text = title,
            modifier = Modifier.padding(start = StepwiseSpacing.small),
            style = MaterialTheme.typography.bodyMedium,
        )
    }
}
