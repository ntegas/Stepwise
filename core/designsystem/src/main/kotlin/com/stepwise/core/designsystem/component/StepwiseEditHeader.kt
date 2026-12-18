package com.stepwise.core.designsystem.component

import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow

/** A centered editor title with contextual text actions. A single Done action sits on the right. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StepwiseEditHeader(
    title: String,
    onClose: () -> Unit,
    closeLabel: String,
    saveLabel: String? = null,
    onSave: (() -> Unit)? = null,
    enabled: Boolean = true,
    closeDescription: String? = null,
    closeEnabled: Boolean = true,
) {
    val hasSave = saveLabel != null && onSave != null
    val close: @Composable () -> Unit = {
        TextButton(
            onClick = onClose,
            enabled = closeEnabled,
            modifier = Modifier.semantics { if (closeDescription != null) contentDescription = closeDescription },
        ) {
            Text(
                text = closeLabel,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = if (hasSave) FontWeight.Normal else FontWeight.SemiBold,
            )
        }
    }
    CenterAlignedTopAppBar(
        title = {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        },
        colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
        navigationIcon = { if (hasSave) close() },
        actions = {
            if (onSave != null && saveLabel != null) {
                TextButton(onClick = onSave, enabled = enabled) {
                    Text(saveLabel, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
                }
            } else {
                close()
            }
        },
    )
}
