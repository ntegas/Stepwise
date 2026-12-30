package com.stepwise.app.ui.lists

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.stepwise.app.R
import com.stepwise.app.design.Chips
import com.stepwise.app.design.Icon
import com.stepwise.app.design.Option
import com.stepwise.app.design.SettingRow
import com.stepwise.app.design.Toggle
import com.stepwise.app.text.Words
import com.stepwise.app.ui.form.Caption
import com.stepwise.app.ui.form.GoalPanel
import com.stepwise.app.ui.parts.How
import com.stepwise.app.ui.parts.NumberBox
import com.stepwise.app.ui.scene
import com.stepwise.domain.model.Item
import com.stepwise.domain.model.ListShow

fun showValue(
    words: Words,
    show: ListShow,
): String =
    when (show) {
        ListShow.Hidden -> words.get(R.string.none)
        ListShow.All -> words.get(R.string.show_all_value)
        is ListShow.Parts -> words.get(R.string.per_day, show.count)
        ListShow.Anytime -> words.get(R.string.anytime)
    }

/** The two settings of a list, the same when it is created and later. */
@Composable
fun ListSettings(
    list: Item,
    first: Boolean = true,
    onNewGoal: (() -> Unit)? = null,
    onEdit: (Item) -> Unit,
) = Column {
    val scene = scene
    var opened by rememberSaveable { mutableStateOf("") }
    val turn = { name: String -> opened = if (opened == name) "" else name }
    val show = list.show
    SettingRow(
        Icon.Today,
        scene.text(R.string.show_row),
        showValue(scene.words, show),
        opened == "show",
        first,
        show != ListShow.Hidden,
        { turn("show") },
    ) { ShowPanel(show) { onEdit(list.copy(show = it)) } }
    val goal = list.goalId?.let(scene.data.goals::get)
    val none = scene.text(R.string.none)
    SettingRow(
        Icon.Goal,
        scene.text(
            R.string.row_goal,
        ),
        goal?.title ?: none,
        opened == "goal",
        isSet = goal != null,
        onTap = {
            turn("goal")
        },
    ) {
        GoalPanel(
            list.goalId,
            list.goalAmount,
            onNewGoal,
        ) { id, amount -> onEdit(list.copy(goalId = id, goalAmount = amount)) }
    }
}

private const val USUAL = 10
private const val WEEK = 7
private const val MAX = 500.0
private val COUNTS = listOf(5, 10, 20)

@Composable
private fun ShowPanel(
    show: ListShow,
    onEdit: (ListShow) -> Unit,
) = Column {
    val scene = scene
    val hidden = scene.text(R.string.show_hidden_note)
    val all = scene.text(R.string.show_all_note)
    val parts = show as? ListShow.Parts
    Option(scene.text(R.string.show_hidden), show == ListShow.Hidden, first = true, note = hidden, onTap = {
        onEdit(ListShow.Hidden)
    })
    Option(scene.text(R.string.show_all), show == ListShow.All, note = all, onTap = { onEdit(ListShow.All) })
    val partsNote = scene.text(R.string.show_parts_note)
    Option(scene.text(R.string.show_parts), parts != null, note = partsNote, onTap = {
        if (parts ==
            null
        ) {
            onEdit(ListShow.Parts(USUAL))
        }
    }) {
        PartsPanel(parts ?: ListShow.Parts(USUAL), onEdit)
    }
    val anytime = scene.text(R.string.show_anytime_note)
    Option(scene.text(R.string.show_anytime), show == ListShow.Anytime, note = anytime, onTap = {
        onEdit(ListShow.Anytime)
    })
    How(R.array.info_show)
}

@Composable
private fun PartsPanel(
    show: ListShow.Parts,
    onEdit: (ListShow) -> Unit,
) = Column {
    val scene = scene
    var isOther by rememberSaveable { mutableStateOf(show.count !in COUNTS) }
    Caption(scene.text(R.string.parts_count))
    Chips(COUNTS.map { it.toString() } + scene.text(R.string.other), {
        if (it ==
            COUNTS.size
        ) {
            isOther
        } else {
            !isOther && COUNTS[it] == show.count
        }
    }) {
        isOther = it == COUNTS.size
        COUNTS.getOrNull(it)?.let { count -> onEdit(show.copy(count = count)) }
    }
    if (isOther) {
        val label = scene.text(R.string.parts_count_label)
        NumberBox(label, show.count.toDouble(), Modifier.fillMaxWidth().padding(top = 12.dp), isWhole = true) { typed ->
            typed?.takeIf { it in 1.0..MAX }?.let { onEdit(show.copy(count = it.toInt())) }
        }
    }
    Caption(scene.text(R.string.parts_days))
    val order = scene.words.inOrder()
    Chips(order.map { scene.words.weekdayShort(it) }, { order[it] in show.days }, fill = true) { at ->
        val next = if (order[at] in show.days) show.days - order[at] else show.days + order[at]
        if (next.isNotEmpty()) onEdit(show.copy(days = next))
    }
    Toggle(scene.text(R.string.relearn), show.relearnAfter != null, scene.text(R.string.relearn_note)) { on ->
        onEdit(show.copy(relearnAfter = WEEK.takeIf { on }))
    }
}
