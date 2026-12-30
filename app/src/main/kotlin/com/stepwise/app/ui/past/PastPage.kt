package com.stepwise.app.ui.past

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.stepwise.app.R
import com.stepwise.app.RowRef
import com.stepwise.app.design.Card
import com.stepwise.app.design.Divider
import com.stepwise.app.design.Head
import com.stepwise.app.design.Icon
import com.stepwise.app.design.Note
import com.stepwise.app.design.Ring
import com.stepwise.app.design.Txt
import com.stepwise.app.design.colors
import com.stepwise.app.design.tap
import com.stepwise.app.ui.Page
import com.stepwise.app.ui.Route
import com.stepwise.app.ui.Scene
import com.stepwise.app.ui.deed.HoursAndMinutes
import com.stepwise.app.ui.form.Gone
import com.stepwise.app.ui.lists.More
import com.stepwise.app.ui.lists.PORTION
import com.stepwise.app.ui.parts.DeedRow
import com.stepwise.app.ui.parts.MarkButtons
import com.stepwise.app.ui.parts.RowMode
import com.stepwise.app.ui.parts.rememberRows
import com.stepwise.app.ui.scene
import com.stepwise.domain.engine.Line
import com.stepwise.domain.engine.TimeSpent
import com.stepwise.domain.model.Mark
import kotlinx.datetime.LocalDate

/** The rows of a history. Each one opens and can be corrected. */
@Composable
fun MarkRows(
    marks: List<Mark>,
    withName: Boolean = false,
) = Column {
    val scene = scene
    var limit by rememberSaveable { mutableIntStateOf(PORTION) }
    Card {
        marks.take(limit).forEachIndexed { at, mark ->
            val item = scene.data.items[mark.itemId] ?: return@forEachIndexed
            val line = scene.moment.planner.line(item, mark.key, mark.day)
            if (at > 0) Divider()
            Row(
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = 52.dp)
                    .tap { scene.go.to(Route.Past(item.id, mark.key, mark.day.toString())) }
                    .padding(horizontal = 14.dp, vertical = 4.dp),
                Arrangement.spacedBy(12.dp),
                Alignment.CenterVertically,
            ) {
                Ring(mark.state, 22.dp)
                val day = scene.words.shortDay(mark.day, scene.moment.today)
                Txt(
                    if (withName) "${item.title}, ${scene.words.date(mark.day, scene.moment.today)}" else day,
                    Modifier.weight(1f),
                )
                Txt(result(scene, line), size = 15, color = colors.second)
                Icon(Icon.Next, size = 16.dp, color = colors.second)
            }
        }
    }
    More(marks.size - limit) { limit += PORTION }
}

/** "10 из 10 · 28 мин" */
private fun result(
    scene: Scene,
    line: Line,
): String {
    val seconds = TimeSpent(scene.data).ofLine(line)
    return listOfNotNull(
        scene.text(R.string.of_count, line.stepsDone, line.steps.size).takeIf { line.steps.isNotEmpty() },
        scene.words.duration(seconds).takeIf { seconds > 0 },
    ).joinToString(" · ")
}

@Composable
fun PastPage(route: Route.Past) {
    val scene = scene
    val day = LocalDate.parse(route.day)
    val item = scene.data.items[route.itemId] ?: return Gone()
    val line = scene.moment.planner.line(item, route.key, day)
    val at = RowRef(item.id, route.key, line.id, day)
    val rows = rememberRows()
    Page {
        Head(scene.words.shortDay(day, scene.moment.today), { scene.go.back() }, scene.text(R.string.back))
        val result = result(scene, line)
        val under = if (result.isEmpty()) item.title else "${item.title} · $result"
        Txt(under, Modifier.padding(start = 4.dp, end = 4.dp, bottom = 12.dp), 15, color = colors.second)
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (line.steps.isEmpty()) {
                MarkButtons(line.state) { scene.actions.set(at, it) }
            } else {
                Card {
                    line.steps.forEachIndexed {
                        index,
                        step,
                        ->
                        DeedRow(line, step, day, rows, index == 0, mode = RowMode.TOP_STEP)
                    }
                }
            }
            if (line.state != null) {
                Card(padding = PaddingValues(12.dp)) {
                    HoursAndMinutes(TimeSpent(scene.data).ofLine(line)) { scene.actions.time(at, it) }
                }
            }
        }
        Note(scene.text(R.string.past_note), Modifier.padding(start = 4.dp, end = 4.dp, top = 12.dp))
    }
}
