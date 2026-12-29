package com.stepwise.feature.tasksinbox

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.stepwise.core.common.buildListCopyText
import com.stepwise.core.designsystem.component.rememberClipboardCopy
import com.stepwise.core.model.TaskWithStatus

/** The "copy list" action (⋮ menu), wired to the system clipboard via the shared helper. */
@Composable
internal fun copyListAction(
    title: String,
    tasks: List<TaskWithStatus>,
): () -> Unit {
    val copyLabel = stringResource(R.string.task_list_copy)
    val copiedMessage = stringResource(R.string.task_list_copied)
    val copy = rememberClipboardCopy(copiedMessage)
    val itemTitles = tasks.map { it.task.title }
    return { copy(copyLabel, buildListCopyText(title, itemTitles)) }
}
