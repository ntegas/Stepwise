package com.stepwise.app.ui.past

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.stepwise.app.Notice
import com.stepwise.app.R
import com.stepwise.app.design.Card
import com.stepwise.app.design.Divider
import com.stepwise.app.design.Icon
import com.stepwise.app.design.IconButton
import com.stepwise.app.design.Ring
import com.stepwise.app.design.Txt
import com.stepwise.app.design.colors
import com.stepwise.app.design.tap
import com.stepwise.app.ui.Route
import com.stepwise.app.ui.Scene
import com.stepwise.app.ui.lists.More
import com.stepwise.app.ui.lists.PORTION
import com.stepwise.app.ui.parts.PillField
import com.stepwise.app.ui.scene
import com.stepwise.domain.engine.Gain
import com.stepwise.domain.model.Item
import com.stepwise.domain.model.ListShow
import com.stepwise.domain.model.MarkState
import com.stepwise.domain.model.Measure
import com.stepwise.domain.model.Metric
import kotlinx.datetime.LocalDate

/** One row of the history of a goal. Lines of a list done on one day are one row. */
private data class GainRow(
    val gain: Gain,
    val list: Item?,
    /** How many lines were done in full. */
    val count: Int,
)

private fun rowsOf(
    scene: Scene,
    gains: List<Gain>,
): List<GainRow> {
    val listOf = { gain: Gain ->
        gain.itemId?.let(scene.data.items::get)?.let(scene.data::parent)?.takeIf {
            it.isList &&
                it.show is ListShow.Parts
        }
    }
    return gains
        .groupBy { gain -> listOf(gain)?.let { "${it.id}|${gain.day}" } ?: gain }
        .values
        .map { same ->
            val sum = same.first().copy(value = same.sumOf { it.value }, partial = same.sumOf { it.partial })
            GainRow(sum, listOf(same.first()), same.count { it.partial == 0 })
        }.sortedByDescending { it.gain.day }
}

/** What moved the goal, the newest first. An entry opens to be corrected; a number typed by hand is corrected here. */
@Composable
fun GainRows(
    gains: List<Gain>,
    measure: Measure,
    shown: Int = PORTION,
) = Column {
    val scene = scene
    var limit by rememberSaveable { mutableIntStateOf(shown) }
    val rows = remember(gains) { rowsOf(scene, gains) }
    Card {
        rows.take(limit).forEachIndexed { at, row ->
            if (at > 0) Divider()
            if (row.gain.entryId != null) TypedRow(row.gain, measure) else DoneRow(row, measure)
        }
    }
    if (shown == PORTION) More(rows.size - limit) { limit += PORTION }
}

@Composable
private fun DoneRow(
    row: GainRow,
    measure: Measure,
) {
    val scene = scene
    val gain = row.gain
    val today = scene.moment.today
    val item = gain.itemId?.let(scene.data.items::get)
    val state =
        if (row.list == null) {
            item?.let { scene.data.mark(it.id, gain.key.orEmpty()) }?.state ?: MarkState.DONE
        } else {
            MarkState.DONE.takeIf { row.count >= ((row.list.show as? ListShow.Parts)?.count ?: 0) } ?: MarkState.PARTIAL
        }
    val open = {
        when {
            row.list != null -> scene.go.to(Route.ItemList(row.list.id))
            item != null && gain.key != null ->
                scene.go.to(
                    Route.Past(item.id, gain.key.orEmpty(), gain.day.toString()),
                )
        }
    }
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp)
            .tap(onTap = open)
            .padding(horizontal = 14.dp, vertical = 4.dp),
        Arrangement.spacedBy(12.dp),
        Alignment.CenterVertically,
    ) {
        Ring(state, 22.dp)
        val name = row.list?.title ?: item?.title.orEmpty()
        Txt("$name, ${dayOf(scene, gain.day)}", Modifier.weight(1f))
        val text =
            when {
                gain.partial > 0 && gain.value == 0.0 -> scene.text(R.string.partly)
                measure.metric == Metric.STAGES || measure.metric == Metric.NONE -> ""
                else -> scene.words.gain(measure, gain.value)
            }
        Txt(text, size = 15, color = colors.second)
        Icon(Icon.Next, size = 16.dp, color = colors.second)
    }
}

private fun dayOf(
    scene: Scene,
    day: LocalDate,
): String = scene.words.date(day, scene.moment.today)

@Composable
private fun TypedRow(
    gain: Gain,
    measure: Measure,
) {
    val scene = scene
    val entry = gain.entryId?.let(scene.data.goalEntries::get) ?: return
    val goal = scene.data.goals[entry.goalId] ?: return
    Row(
        Modifier.fillMaxWidth().heightIn(min = 52.dp).padding(start = 14.dp, end = 8.dp, top = 4.dp, bottom = 4.dp),
        Arrangement.spacedBy(12.dp),
        Alignment.CenterVertically,
    ) {
        Ring(MarkState.DONE, 22.dp)
        val name =
            if (gain.isStart) {
                scene.text(
                    R.string.had_before,
                )
            } else {
                scene.text(R.string.typed_by_hand, dayOf(scene, gain.day))
            }
        Txt(name, Modifier.weight(1f))
        val unit =
            when (measure.metric) {
                Metric.MONEY -> scene.data.settings.currency
                Metric.TIME -> scene.text(R.string.hours_short)
                else -> measure.unit
            }
        PillField(name, gain.value, unit, isUnitFirst = measure.metric == Metric.MONEY) {
            scene.actions.goalAmount(
                goal,
                it ?: 0.0,
                entry.id,
            )
        }
        IconButton(Icon.Close, scene.text(R.string.line_remove, name), color = colors.second, size = 20.dp) {
            scene.actions.goalAmount(goal, null, entry.id, Notice(R.string.notice_deleted, name))
        }
    }
}
