package com.stepwise.core.common

/**
 * Plain text for copying a title and its rows to the clipboard - the title, then each row on
 * its own line, in the same order they're shown. One shared format for every "copy as text"
 * action (a list's actions, a routine day's steps, ...) rather than a separate one per screen -
 * deliberately carries no status/date per row, just the order a reader would act on.
 */
fun buildListCopyText(
    title: String,
    rowTitles: List<String>,
): String =
    if (rowTitles.isEmpty()) {
        title
    } else {
        (listOf(title) + rowTitles).joinToString("\n")
    }
