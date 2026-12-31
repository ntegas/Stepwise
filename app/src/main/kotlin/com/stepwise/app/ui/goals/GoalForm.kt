package com.stepwise.app.ui.goals

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.stepwise.app.R
import com.stepwise.app.design.Button
import com.stepwise.app.design.Card
import com.stepwise.app.design.Fold
import com.stepwise.app.design.Head
import com.stepwise.app.design.Icon
import com.stepwise.app.design.IconButton
import com.stepwise.app.design.Note
import com.stepwise.app.design.Option
import com.stepwise.app.design.Section
import com.stepwise.app.design.Segments
import com.stepwise.app.design.SettingRow
import com.stepwise.app.design.colors
import com.stepwise.app.newId
import com.stepwise.app.ui.Page
import com.stepwise.app.ui.Route
import com.stepwise.app.ui.form.DeleteButton
import com.stepwise.app.ui.form.Gone
import com.stepwise.app.ui.form.Keep
import com.stepwise.app.ui.form.Unfinished
import com.stepwise.app.ui.parts.Explained
import com.stepwise.app.ui.parts.LinesEditor
import com.stepwise.app.ui.parts.LinesState
import com.stepwise.app.ui.parts.MonthPicker
import com.stepwise.app.ui.parts.NameField
import com.stepwise.app.ui.parts.NumberBox
import com.stepwise.app.ui.parts.WordBox
import com.stepwise.app.ui.parts.rememberLines
import com.stepwise.app.ui.scene
import com.stepwise.domain.Backup
import com.stepwise.domain.engine.Gain
import com.stepwise.domain.engine.plusMonths
import com.stepwise.domain.model.Area
import com.stepwise.domain.model.Goal
import com.stepwise.domain.model.Metric
import kotlinx.serialization.Serializable

/** A goal while it is being written, with what is saved next to it. */
@Serializable
data class GoalDraft(
    val goal: Goal,
    val start: Double? = null,
    val helpers: Set<String> = emptySet(),
    /** The stages, only in what is kept unfinished. */
    val lines: List<String> = emptyList(),
) {
    fun edit(change: Goal.() -> Goal) = copy(goal = goal.change())

    /** Without a count there is nothing to keep of the numbers typed before. */
    fun cleaned(): GoalDraft {
        val metric = goal.metric
        val isCounted = metric != Metric.NONE && metric != Metric.STAGES
        return edit {
            copy(
                title = title.trim(),
                unit = if (metric == Metric.AMOUNT) unit.trim() else "",
                target = target?.takeIf { isCounted && it > 0 },
            )
        }
    }

    companion object {
        val SAVER =
            Saver<GoalDraft, String>(
                { Backup.json.encodeToString(serializer(), it) },
                { Backup.json.decodeFromString(serializer(), it) },
            )
    }
}

/** The first choice is the simplest one: nothing to count. */
private val METRICS = listOf(Metric.NONE) + (Metric.entries - Metric.NONE)

/** "Новая цель". [note] is there when the goal is created from a deed or a list and gets linked to it at once. */
@Composable
fun NewGoalForm(
    head: @Composable () -> Unit,
    area: Area? = null,
    note: String = "",
    button: Int = R.string.goal_create,
    unfinished: Unfinished? = null,
    onSaved: (Goal) -> Unit,
) {
    val scene = scene
    val today = scene.moment.today
    val kept = remember { unfinished?.read(GoalDraft.serializer()) }
    val lines = rememberLines(kept?.lines.orEmpty())
    var draft by rememberSaveable(stateSaver = GoalDraft.SAVER) {
        mutableStateOf(
            kept?.copy(
                goal = kept.goal.copy(createdOn = today),
                helpers = kept.helpers.filter { scene.data.items[it]?.isLive == true }.toSet(),
            ) ?: GoalDraft(Goal(newId(), "", today, area)),
        )
    }
    val written = draft.copy(lines = lines.all)
    val isClean = written == GoalDraft(Goal(draft.goal.id, "", draft.goal.createdOn, area))
    Keep(unfinished, GoalDraft.serializer(), written.takeUnless { isClean })
    GoalForm(draft, lines, head, note, scene.text(button), { draft = it }, canLink = note.isEmpty()) {
        val done = draft.cleaned()
        unfinished?.drop()
        scene.actions.saveGoal(done.goal, done.start, lines.all, done.helpers)
        onSaved(done.goal)
    }
}

@Composable
fun EditGoalPage(route: Route.EditGoal) {
    val scene = scene
    val goal = scene.data.goals[route.goalId]
    if (goal == null || goal.deletedOn != null) return Gone()
    val start = scene.data.goalEntries[Gain.startId(goal.id)]?.amount
    var draft by rememberSaveable(stateSaver = GoalDraft.SAVER) { mutableStateOf(GoalDraft(goal, start)) }
    val head: @Composable () -> Unit = {
        Head(scene.text(R.string.goal_edit), { scene.go.back() }, scene.text(R.string.back))
    }
    val foot: @Composable () -> Unit = {
        DeleteButton(R.string.goal_delete) {
            scene.actions.deleteGoal(goal)
            scene.go.backFrom(goal.id)
        }
    }
    GoalForm(draft, null, head, "", scene.text(R.string.save), {
        draft = it
    }, canRecount = scene.moment.editing.canRecount(goal), foot = foot) {
        val done = draft.cleaned()
        scene.actions.saveGoal(done.goal, done.start)
        scene.go.back()
    }
}

/** A goal for a deed or a list that is stored already. */
@Composable
fun GoalForPage(route: Route.GoalFor) {
    val scene = scene
    val item = scene.data.items[route.itemId] ?: return Gone()
    val head: @Composable () -> Unit = {
        Head(scene.text(R.string.new_goal), { scene.go.back() }, scene.text(R.string.back))
    }
    val note = scene.text(if (item.isList) R.string.goal_for_list else R.string.goal_for_edit)
    NewGoalForm(head, item.area, note, R.string.goal_save_link) { goal ->
        scene.actions.link(setOf(item.id), goal.id)
        scene.go.back()
    }
}

@Composable
private fun GoalForm(
    draft: GoalDraft,
    lines: LinesState?,
    head: @Composable () -> Unit,
    note: String,
    button: String,
    onDraft: (GoalDraft) -> Unit,
    canLink: Boolean = false,
    canRecount: Boolean = true,
    foot: (@Composable () -> Unit)? = null,
    onSave: () -> Unit,
) = Page(foot = { Button(button, Modifier.fillMaxWidth(), enabled = draft.goal.title.isNotBlank(), onTap = onSave) }) {
    val scene = scene
    val goal = draft.goal
    head()
    if (note.isNotEmpty()) Note(note, Modifier.padding(horizontal = 4.dp), 15)
    val name = scene.text(R.string.goal_wish)
    NameField(goal.title, Modifier.padding(top = 18.dp), name, scene.text(R.string.goal_name)) {
        onDraft(draft.edit { copy(title = it) })
    }
    MetricPicker(goal.metric, canRecount) { metric -> onDraft(draft.edit { copy(metric = metric) }) }
    key(goal.metric) { Numbers(draft, onDraft) }
    if (goal.metric == Metric.STAGES && lines != null) LinesEditor(lines, isStages = true)
    Rows(draft, canLink, onDraft)
    foot?.invoke()
}

@Composable
private fun MetricPicker(
    metric: Metric,
    canChange: Boolean,
    onPick: (Metric) -> Unit,
) = Column {
    val scene = scene
    var isHelp by rememberSaveable { mutableStateOf(false) }
    Section(scene.text(R.string.goal_count)) {
        IconButton(Icon.Info, scene.text(R.string.how), color = colors.accent) { isHelp = !isHelp }
    }
    Fold(isHelp) {
        Card(Modifier.padding(bottom = 10.dp), PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 16.dp)) {
            Explained(R.array.info_goal)
        }
    }
    val names = scene.words.array(R.array.goal_metrics)
    val notes = scene.words.array(R.array.goal_metric_notes)
    Card(padding = PaddingValues(horizontal = 14.dp)) {
        METRICS.filter { canChange || it == metric }.forEachIndexed { at, each ->
            Option(
                names[each.ordinal],
                each == metric,
                at == 0,
                notes[each.ordinal],
                isStrong = true,
                onTap = { onPick(each) },
            )
        }
    }
    if (!canChange) Note(scene.text(R.string.goal_count_fixed), Modifier.padding(start = 4.dp, end = 4.dp, top = 8.dp))
}

/** How much is wanted, in what, and how much there is already. */
@Composable
private fun Numbers(
    draft: GoalDraft,
    onDraft: (GoalDraft) -> Unit,
) {
    val scene = scene
    val goal = draft.goal
    val currency = scene.data.settings.currency
    val labels =
        when (goal.metric) {
            Metric.NONE, Metric.STAGES -> return
            Metric.TIME -> scene.text(R.string.goal_hours) to scene.text(R.string.goal_had)
            Metric.TIMES -> scene.text(R.string.goal_times) to scene.text(R.string.goal_had)
            Metric.AMOUNT -> scene.text(R.string.goal_amount) to scene.text(R.string.goal_had)
            Metric.MONEY -> scene.text(R.string.goal_amount_in, currency) to scene.text(R.string.goal_had_in, currency)
        }
    val isWhole = goal.metric == Metric.TIMES
    Row(Modifier.fillMaxWidth().padding(top = 12.dp), Arrangement.spacedBy(10.dp)) {
        NumberBox(labels.first, goal.target, Modifier.weight(1f), isWhole, onCard = false) {
            onDraft(draft.edit { copy(target = it) })
        }
        if (goal.metric == Metric.AMOUNT) {
            val hint = scene.text(R.string.goal_unit_hint)
            WordBox(scene.text(R.string.goal_unit), goal.unit, hint, Modifier.weight(1f)) {
                onDraft(draft.edit { copy(unit = it) })
            }
        }
        NumberBox(
            labels.second,
            draft.start,
            Modifier.weight(1f),
            isWhole,
            onCard = false,
        ) { onDraft(draft.copy(start = it)) }
    }
}

@Composable
private fun Rows(
    draft: GoalDraft,
    canLink: Boolean,
    onDraft: (GoalDraft) -> Unit,
) = Card(Modifier.padding(top = 12.dp)) {
    val scene = scene
    val goal = draft.goal
    val none = scene.text(R.string.none)
    var opened by rememberSaveable { mutableStateOf("") }
    val turn = { name: String -> opened = if (opened == name) "" else name }
    val area = goal.area
    SettingRow(
        Icon.Grow,
        scene.text(R.string.row_area),
        area?.let(scene.words::area) ?: none,
        opened == "area",
        first = true,
        isSet = area != null,
        onTap = { turn("area") },
    ) {
        Column {
            Area.entries.forEachIndexed { at, each ->
                Option(
                    scene.words.area(each),
                    each == area,
                    at == 0,
                    onTap = { onDraft(draft.edit { copy(area = each) }) },
                )
            }
            Option(scene.text(R.string.area_none), area == null, onTap = { onDraft(draft.edit { copy(area = null) }) })
        }
    }
    val today = scene.moment.today
    val deadline = goal.deadline
    SettingRow(
        Icon.Flag,
        scene.text(R.string.goal_deadline_row),
        deadline?.let { scene.text(R.string.goal_until, scene.words.date(it, today)) } ?: none,
        opened == "deadline",
        isSet = deadline != null,
        onTap = { turn("deadline") },
    ) {
        Column {
            Segments(scene.words.array(R.array.goal_deadline_kinds).toList(), if (deadline == null) 0 else 1) { at ->
                onDraft(draft.edit { copy(deadline = if (at == 0) null else deadline ?: today.plusMonths(1)) })
            }
            if (deadline != null) {
                MonthPicker(deadline, { it == deadline }) { day -> onDraft(draft.edit { copy(deadline = day) }) }
            }
        }
    }
    if (canLink && goal.metric != Metric.STAGES) {
        val count = draft.helpers.size
        SettingRow(
            Icon.Steps,
            scene.text(R.string.goal_link),
            if (count == 0) "" else count.toString(),
            opened == "link",
            onTap = { turn("link") },
        ) {
            Linker(goal.id, draft.helpers) { id, isOn ->
                onDraft(draft.copy(helpers = if (isOn) draft.helpers + id else draft.helpers - id))
            }
        }
    }
}
