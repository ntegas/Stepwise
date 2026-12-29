package com.stepwise.core.designsystem.component

import android.content.ClipData
import android.os.Build
import android.widget.Toast
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.launch

/**
 * The one "write plain text to the clipboard" action every copy-as-text feature shares (a
 * list, a routine day, ...) - same Android-13-aware confirmation every time, so no caller needs
 * its own copy of the "does this OS version already show its own 'Copied' banner" check.
 * [copiedMessage] is the caller's own localized confirmation string, shown only below Android 13,
 * which already surfaces a system one for any clipboard write.
 */
@Composable
fun rememberClipboardCopy(copiedMessage: String): (label: String, text: String) -> Unit {
    val clipboard = LocalClipboard.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    return { label, text ->
        scope.launch {
            clipboard.setClipEntry(ClipEntry(ClipData.newPlainText(label, text)))
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
                Toast.makeText(context, copiedMessage, Toast.LENGTH_SHORT).show()
            }
        }
    }
}
