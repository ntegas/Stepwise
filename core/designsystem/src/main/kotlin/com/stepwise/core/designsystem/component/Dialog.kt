package com.stepwise.core.designsystem.component

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

/**
 * The one dialog shell every confirmation/destructive-action AND form-entry
 * flow uses (DEVELOPMENT_PROTOCOL.md rule 20). All text is caller-supplied —
 * no string literal here (rule 25).
 *
 * Pass [text] for a plain message, or [content] for a form (text fields,
 * pickers, inline error text) in place of it; when both are given [content]
 * wins. [confirmEnabled] lets a form dialog disable Save while invalid or
 * in flight, same as any other button in the design system.
 */
@Composable
fun StepwiseDialog(
    title: String,
    confirmLabel: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    text: String? = null,
    dismissLabel: String? = null,
    confirmEnabled: Boolean = true,
    dismissEnabled: Boolean = true,
    content: (@Composable () -> Unit)? = null,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = modifier,
        title = { Text(title) },
        text = content ?: text?.let { { Text(it) } },
        confirmButton = {
            TextButton(onClick = onConfirm, enabled = confirmEnabled) { Text(confirmLabel) }
        },
        dismissButton =
            dismissLabel?.let {
                { TextButton(onClick = onDismiss, enabled = dismissEnabled) { Text(it) } }
            },
    )
}
