package com.stepwise.app.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.stepwise.app.R
import com.stepwise.app.design.Button
import com.stepwise.app.design.ButtonKind
import com.stepwise.app.design.Card
import com.stepwise.app.design.Divider
import com.stepwise.app.design.Empty
import com.stepwise.app.design.Head
import com.stepwise.app.design.Icon
import com.stepwise.app.design.Note
import com.stepwise.app.design.Txt
import com.stepwise.app.design.W500
import com.stepwise.app.design.colors
import com.stepwise.app.design.tap
import com.stepwise.app.ui.Page
import com.stepwise.app.ui.Route
import com.stepwise.app.ui.Scene
import com.stepwise.app.ui.scene
import com.stepwise.domain.engine.Past
import com.stepwise.domain.engine.Progress
import com.stepwise.domain.model.Goal
import com.stepwise.domain.model.Item
import kotlin.math.floor

private const val PERCENT = 100

/** One thing put away: a deed, a list or a goal. */
class Archived(
    val icon: Icon,
    val name: String,
    val note: String,
    val onOpen: () -> Unit,
    val onRestore: () -> Unit,
)

fun archived(scene: Scene): List<Archived> {
    val data = scene.data
    val items =
        data.items.values
            .filter { it.archivedOn != null && it.deletedOn == null }
            .map { checkNotNull(it.archivedOn) to ofItem(scene, it) }
    val goals =
        data.goals.values
            .filter { it.archivedOn != null && it.deletedOn == null }
            .map { checkNotNull(it.archivedOn) to ofGoal(scene, it) }
    return (items + goals).sortedByDescending { it.first }.map { it.second }
}

private fun ofItem(
    scene: Scene,
    item: Item,
): Archived {
    val words = scene.words
    val note =
        if (item.isList) {
            val lines = scene.data.children(item.id).size
            listOf(scene.text(R.string.kind_list), words.count(R.plurals.deeds, lines))
        } else {
            val past = Past(scene.data, item)
            val sum = past.gains.sumOf { it.value }
            listOfNotNull(scene.text(R.string.kind_deed), words.long(past.measure, sum).takeIf { sum > 0 })
        }
    val icon = if (item.isList) Icon.List else Icon.Today
    val open = { scene.go.open(scene.data, item) }
    return Archived(icon, item.title, note.joinToString(" · "), open) { scene.actions.restore(item) }
}

private fun ofGoal(
    scene: Scene,
    goal: Goal,
): Archived {
    val progress = Progress(scene.data).of(goal)
    val share = scene.text(R.string.percent, floor(progress.share * PERCENT).toInt()).takeIf { progress.target != null }
    val note = listOfNotNull(scene.text(R.string.kind_goal), share).joinToString(" · ")
    return Archived(Icon.Goal, goal.title, note, { scene.go.to(Route.GoalPage(goal.id)) }) {
        scene.actions.changeGoal(goal.id) { copy(archivedOn = null) }
    }
}

@Composable
fun ArchivePage() =
    Page {
        val scene = scene
        val all = archived(scene)
        Head(scene.text(R.string.archive), { scene.go.back() }, scene.text(R.string.back))
        if (all.isEmpty()) {
            Empty(Icon.Box, scene.text(R.string.archive_empty), scene.text(R.string.archive_empty_text))
            return@Page
        }
        Txt(
            scene.text(R.string.archive_note),
            Modifier.padding(start = 4.dp, end = 4.dp, bottom = 12.dp),
            15,
            color = colors.second,
        )
        Card { all.forEachIndexed { at, each -> ArchivedRow(each, at == 0) } }
    }

@Composable
private fun ArchivedRow(
    row: Archived,
    isFirst: Boolean,
) = Column {
    if (!isFirst) Divider()
    Row(
        Modifier.fillMaxWidth().heightIn(min = 64.dp).padding(start = 14.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
        Arrangement.spacedBy(12.dp),
        Alignment.CenterVertically,
    ) {
        Icon(row.icon, size = 22.dp, color = colors.second)
        Column(Modifier.weight(1f).heightIn(min = 44.dp).tap(onTap = row.onOpen), Arrangement.Center) {
            Txt(row.name, size = 17, weight = W500)
            Note(row.note)
        }
        Button(scene.text(R.string.archive_restore), kind = ButtonKind.GHOST, height = 44.dp, onTap = row.onRestore)
    }
}
