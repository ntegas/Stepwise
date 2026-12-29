package com.stepwise.core.designsystem.component

import androidx.compose.foundation.layout.Column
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
 * pickers, inline error text) in place of it, or both - a form that also
 * needs a standing message above it (e.g. an inline submit-error line next
 * to its own picker content), which no caller needed until the Block 3
 * "link existing" metric picker (NAVIGATION_FIX_PROMPTS.md D16): until then
 * this silently dropped [text] whenever [content] was also given, with no
 * caller actually relying on that drop - fixed to render both rather than
 * worked around at that one call site, since any future caller combining
 * both would hit the identical silent loss. [confirmEnabled] lets a form
 * dialog disable Save while invalid or in flight, same as any other button
 * in the design system.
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
    val body: (@Composable () -> Unit)? =
        when {
            content != null && text != null -> {
                {
                    Column {
                        Text(text)
                        content()
                    }
                }
            }
            content != null -> content
            text != null -> {
                { Text(text) }
            }
            else -> null
        }
    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = modifier,
        title = { Text(title) },
        text = body,
        confirmButton = {
            TextButton(onClick = onConfirm, enabled = confirmEnabled) { Text(confirmLabel) }
        },
        dismissButton =
            dismissLabel?.let {
                { TextButton(onClick = onDismiss, enabled = dismissEnabled) { Text(it) } }
            },
    )
}
