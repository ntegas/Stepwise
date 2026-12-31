package com.stepwise.app.ui.form

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.stepwise.app.R
import com.stepwise.app.design.Button
import com.stepwise.app.design.ButtonKind
import com.stepwise.app.design.Card
import com.stepwise.app.design.Divider
import com.stepwise.app.design.Icon
import com.stepwise.app.design.Note
import com.stepwise.app.design.Section
import com.stepwise.app.design.SettingRow
import com.stepwise.app.design.Txt
import com.stepwise.app.design.W600
import com.stepwise.app.design.colors
import com.stepwise.app.design.silent
import com.stepwise.app.design.tap
import com.stepwise.app.newId
import com.stepwise.app.text.FormWords
import com.stepwise.app.text.Under
import com.stepwise.app.ui.parts.DragList
import com.stepwise.app.ui.parts.NameField
import com.stepwise.app.ui.parts.NoteField
import com.stepwise.app.ui.parts.RowName
import com.stepwise.app.ui.scene
import com.stepwise.domain.model.Item
import com.stepwise.domain.model.Repeat
import com.stepwise.domain.model.Schedule

enum class SettingKey { WHEN, TIME, REPEAT, TIMER, GOAL, AREA, LIST, REMIND, NOTE, ATTACH }

private val DEED_ROWS =
    listOf(
        SettingKey.WHEN,
        SettingKey.TIME,
        SettingKey.REPEAT,
        SettingKey.TIMER,
        SettingKey.GOAL,
        SettingKey.AREA,
        SettingKey.LIST,
        SettingKey.REMIND,
        SettingKey.NOTE,
    )

/** The note goes first: at the end of the rows the owner did not find it. */
private val STEP_ROWS =
    listOf(SettingKey.NOTE, SettingKey.REPEAT, SettingKey.TIME, SettingKey.TIMER, SettingKey.GOAL, SettingKey.REMIND)

/** "Зал" is only a frame for its days: a timer, a note or a list belong to them. */
private val CIRCLE_ROWS =
    listOf(SettingKey.WHEN, SettingKey.TIME, SettingKey.REPEAT, SettingKey.GOAL, SettingKey.AREA, SettingKey.REMIND)

/** A day of a circle comes when its turn does, so it has no repeat, goal or time of its own. */
private val CIRCLE_DAY_ROWS = listOf(SettingKey.NOTE, SettingKey.TIME, SettingKey.REMIND)

/** One deed or one step of the draft with all its settings. */
@Composable
fun DeedForm(
    draft: Draft,
    itemId: String,
    openRow: SettingKey?,
    onNewGoal: (() -> Unit)?,
    onStep: (String) -> Unit,
    onDraft: (Draft) -> Unit,
) = Column {
    val item = draft.item(itemId)
    val isRoot = itemId == draft.rootId && (item.parentId == null || scene.data.items[item.parentId]?.isList == true)
    val parent =
        item.parentId?.takeIf { !isRoot }?.let { id ->
            if (draft.has(id)) draft.item(id) else scene.data.items[id]
        }
    val isCircleDay = parent?.schedule?.repeat is Repeat.Circle
    val edit = { next: Item -> onDraft(draft.put(next)) }
    NameField(item.title, Modifier.padding(top = 18.dp, bottom = 14.dp), hint = scene.text(R.string.name_hint)) {
        edit(item.copy(title = it))
    }
    val rows =
        when {
            isCircleDay -> CIRCLE_DAY_ROWS
            item.schedule.repeat is Repeat.Circle -> CIRCLE_ROWS
            isRoot -> DEED_ROWS
            else -> STEP_ROWS
        }
    SettingRows(item, draft.children(itemId), rows, isRoot, openRow, onNewGoal, edit)
    if (isRoot || isCircleDay) Steps(draft, item, onStep, onDraft, canAttach = !isCircleDay)
}

@Composable
fun SettingRows(
    item: Item,
    steps: List<Item>,
    rows: List<SettingKey>,
    isRoot: Boolean,
    openRow: SettingKey?,
    onNewGoal: (() -> Unit)?,
    onEdit: Edit,
) = Card {
    val scene = scene
    val words = FormWords(scene.words, scene.moment.today)
    var opened by rememberSaveable { mutableStateOf(openRow) }
    val none = scene.text(R.string.none)

    @Composable
    fun row(
        key: SettingKey,
        icon: Icon,
        name: Int,
        value: String,
        panel: @Composable () -> Unit,
    ) = SettingRow(icon, scene.text(name), value, opened == key, rows.first() == key, value != none, {
        opened =
            key.takeIf { opened != key }
    }, panel)

    rows.forEach { key ->
        when (key) {
            SettingKey.WHEN ->
                row(
                    key,
                    Icon.Calendar,
                    R.string.row_when,
                    words.whenValue(item),
                ) { WhenPanel(item, onEdit) }
            SettingKey.TIME ->
                row(
                    key,
                    Icon.Clock,
                    R.string.row_time,
                    item.schedule.time?.let(scene.words::slot) ?: none,
                ) { TimePanel(item, onEdit) }
            SettingKey.REPEAT ->
                row(
                    key,
                    Icon.Repeat,
                    R.string.row_repeat,
                    words.repeatValue(item),
                ) { RepeatPanel(item, steps, isRoot, onEdit) }
            SettingKey.TIMER ->
                row(
                    key,
                    Icon.Play,
                    R.string.row_timer,
                    words.timerValue(item.timer),
                ) { TimerPanel(item, onEdit) }
            SettingKey.GOAL ->
                row(key, Icon.Goal, R.string.row_goal, item.goalId?.let(scene.data.goals::get)?.title ?: none) {
                    GoalPanel(
                        item.goalId,
                        item.goalAmount,
                        onNewGoal,
                    ) { goal, amount -> onEdit(item.copy(goalId = goal, goalAmount = amount)) }
                }
            SettingKey.AREA -> {
                val area = item.goalId?.let(scene.data.goals::get)?.area ?: item.area
                row(key, Icon.Wheel, R.string.row_area, area?.let(scene.words::area) ?: none) {
                    AreaPanel(item.goalId, item.area) { onEdit(item.copy(area = it)) }
                }
            }
            SettingKey.LIST ->
                row(key, Icon.List, R.string.row_list, item.parentId?.let(scene.data.items::get)?.title ?: none) {
                    ListPanel(item.parentId, item.attachedListId) { onEdit(item.copy(parentId = it)) }
                }
            SettingKey.REMIND ->
                row(key, Icon.Bell, R.string.row_remind, words.remindValue(item.schedule.remind)) {
                    RemindPanel(item, onEdit)
                }
            SettingKey.NOTE ->
                row(
                    key,
                    Icon.Note,
                    R.string.row_note,
                    shortNote(item.note).ifEmpty {
                        none
                    },
                ) { NoteField(item.note) { onEdit(item.copy(note = it)) } }
            SettingKey.ATTACH -> Unit
        }
    }
}

private const val SHORT_NOTE = 16

fun shortNote(note: String): String {
    val line =
        note
            .trim()
            .lineSequence()
            .firstOrNull()
            .orEmpty()
    return if (line.length > SHORT_NOTE) line.take(SHORT_NOTE - 1).trimEnd() + "…" else line
}

@Composable
private fun Steps(
    draft: Draft,
    item: Item,
    onStep: (String) -> Unit,
    onDraft: (Draft) -> Unit,
    canAttach: Boolean,
) = Column {
    val scene = scene
    val steps = draft.children(item.id)
    val words = FormWords(scene.words, scene.moment.today)
    val attached = item.attachedListId?.let(scene.data.items::get)
    val isCircle = item.schedule.repeat is Repeat.Circle
    var isAttaching by rememberSaveable { mutableStateOf(false) }
    // The new step has pushed "Добавить шаг" down: it stays in sight, so that steps are added one after another.
    var known by rememberSaveable { mutableIntStateOf(steps.size) }
    val adding = remember { BringIntoViewRequester() }
    LaunchedEffect(steps.size) {
        if (steps.size > known) adding.bringIntoView()
        known = steps.size
    }
    Section(scene.text(R.string.steps))
    Card {
        DragList(steps, { it.id }, { onDraft(draft.order(it)) }) { step, isFirst ->
            Column {
                if (!isFirst) Divider()
                Row(
                    Modifier
                        .fillMaxWidth()
                        .heightIn(
                            min = 64.dp,
                        ).padding(start = 20.dp, end = 8.dp, top = 9.dp, bottom = 9.dp),
                    Arrangement.spacedBy(4.dp),
                    Alignment.CenterVertically,
                ) {
                    val inside = draft.children(step.id).size
                    val under = if (isCircle) scene.words.count(R.plurals.of_exercises, inside) else words.step(step)
                    RowName(
                        step.title,
                        Under(under),
                        isStep = false,
                        isDone = false,
                        Modifier.weight(1f),
                    ) { onStep(step.id) }
                    Icon(Icon.Drag, Modifier.padding(11.dp).silent(), 22.dp, colors.second)
                }
            }
        }
        if (steps.isNotEmpty()) Divider()
        Row(
            Modifier
                .bringIntoViewRequester(adding)
                .fillMaxWidth()
                .heightIn(min = 54.dp)
                .tap {
                    val step = newStep(item, steps, scene.moment.today)
                    onDraft(draft.put(step))
                    onStep(step.id)
                }.padding(horizontal = 16.dp),
            Arrangement.spacedBy(12.dp),
            Alignment.CenterVertically,
        ) {
            Icon(Icon.Plus, size = 22.dp, color = colors.accent)
            Txt(scene.text(R.string.add_step), weight = W600, color = colors.accent)
        }
        if (canAttach && !isCircle) {
            SettingRow(Icon.List, scene.text(R.string.attach_list), attached?.title.orEmpty(), isAttaching, onTap = {
                isAttaching =
                    !isAttaching
            }) {
                AttachPanel(item.attachedListId, item.parentId) { onDraft(draft.put(item.copy(attachedListId = it))) }
            }
        }
    }
    if (isCircle) Note(scene.text(R.string.circle_steps_note), Modifier.padding(start = 4.dp, end = 4.dp, top = 10.dp))
}

internal fun newStep(
    parent: Item,
    steps: List<Item>,
    today: kotlinx.datetime.LocalDate,
) = Item(
    id = newId(),
    title = "",
    createdOn = today,
    parentId = parent.id,
    position = (steps.maxOfOrNull { it.position } ?: -1.0) + 1,
    schedule = Schedule(),
)

@Composable
fun DeleteButton(
    text: Int,
    onTap: () -> Unit,
) = Button(scene.text(text), Modifier.fillMaxWidth().padding(top = 10.dp), ButtonKind.WARN, Icon.Trash, onTap = onTap)
