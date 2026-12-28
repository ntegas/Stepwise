package com.stepwise.feature.tasksinbox

import android.content.ClipData
import android.os.Build
import android.widget.Toast
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.stepwise.core.model.TaskWithStatus
import kotlinx.coroutines.launch

/**
 * Plain text for copying a list to the clipboard - the title, then each action's own title on
 * its own line, in the same order the list shows them. Deliberately carries no status/date per
 * item (owner decision): the point is a plain, repeatable checklist to paste and act on
 * yourself, not a status snapshot pulled out of the app.
 */
internal fun buildListCopyText(
    title: String,
    itemTitles: List<String>,
): String =
    if (itemTitles.isEmpty()) {
        title
    } else {
        (listOf(title) + itemTitles).joinToString("\n")
    }

/** The long-press-title "copy list" action, wired to the system clipboard. */
@Composable
internal fun copyListAction(
    title: String,
    tasks: List<TaskWithStatus>,
): () -> Unit {
    val clipboard = LocalClipboard.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val copyLabel = stringResource(R.string.task_list_copy)
    val copiedMessage = stringResource(R.string.task_list_copied)
    val itemTitles = tasks.map { it.task.title }
    return {
        val text = buildListCopyText(title, itemTitles)
        scope.launch {
            clipboard.setClipEntry(ClipEntry(ClipData.newPlainText(copyLabel, text)))
            // Android 13+ already shows its own "Copied" confirmation on any clipboard write;
            // our own toast below it would just double it up, so only older versions need one.
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
                Toast.makeText(context, copiedMessage, Toast.LENGTH_SHORT).show()
            }
        }
    }
}
