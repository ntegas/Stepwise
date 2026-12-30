package com.stepwise.app.ui.past

import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.stepwise.app.R
import com.stepwise.app.design.Note
import com.stepwise.app.ui.scene
import com.stepwise.domain.model.Item

/** What has been done with a deed, a list or all days of a circle. */
@Composable
fun HistoryView(item: Item) {
    val scene = scene
    val sources = listOf(item) + scene.data.children(item.id).filter { scene.moment.planner.isCircleDay(it) }
    val marks = sources.flatMap { scene.data.marksOf(it.id) }.sortedByDescending { it.day }
    if (marks.isEmpty()) {
        Note(scene.text(R.string.past_empty), Modifier.padding(4.dp))
    } else {
        MarkRows(marks, withName = sources.size > 1)
    }
}
