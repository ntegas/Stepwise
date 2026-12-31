package com.stepwise.app.ui.form

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.stepwise.app.R
import com.stepwise.app.design.Button
import com.stepwise.app.design.Head
import com.stepwise.app.design.Note
import com.stepwise.app.design.Segments
import com.stepwise.app.newId
import com.stepwise.app.ui.Page
import com.stepwise.app.ui.Route
import com.stepwise.app.ui.Scene
import com.stepwise.app.ui.goals.NewGoalForm
import com.stepwise.app.ui.lists.NewListForm
import com.stepwise.app.ui.scene
import com.stepwise.domain.model.Area
import com.stepwise.domain.model.Item
import com.stepwise.domain.model.Schedule
import kotlinx.datetime.LocalDate

/** "Создать": one page for a deed, a list and a goal. */
@Composable
fun CreatePage(route: Route.Create) {
    val scene = scene
    var kind by rememberSaveable { mutableStateOf(route.kind) }
    // "Начать заново" gives a new page.
    var round by rememberSaveable { mutableIntStateOf(0) }
    val context = LocalContext.current
    val top: @Composable () -> Unit = {
        Head(scene.text(R.string.create), { scene.go.back() }, scene.text(R.string.back))
        Segments(listOf(R.string.new_deed, R.string.new_list, R.string.new_goal).map { scene.text(it) }, kind) {
            kind =
                it
        }
    }
    // What was written on one side of the switch waits there while the other side is looked at.
    val sides = rememberSaveableStateHolder()
    sides.SaveableStateProvider("$kind|$round") {
        val unfinished = remember { Unfinished(context, Unfinished.placeOf(route, kind)) }
        val isBegun = rememberSaveable { unfinished.isHere }
        val head: @Composable () -> Unit = {
            top()
            if (isBegun) {
                BegunEarlier {
                    unfinished.drop()
                    round++
                }
            }
        }
        if (kind == 1) {
            NewListForm(head, route.goalId, unfinished)
        } else if (kind == 2) {
            NewGoalForm(head, route.area?.let(Area::valueOf), unfinished = unfinished) { goal ->
                scene.go.back()
                scene.go.to(Route.GoalPage(goal.id))
            }
        } else {
            val clean = blank(scene, route)
            val start =
                unfinished.read(Draft.serializer())?.let { kept ->
                    kept.copy(
                        items = kept.items.map { it.asOf(scene.moment.today, scene.data, it.id == kept.rootId) },
                    )
                }
            DraftPage(start ?: clean, head, null, scene.text(R.string.add), onChange = { draft ->
                val written = draft.cleaned()
                val isClean = written.items.map { it.copy(id = "") } == clean.items.map { it.copy(id = "") }
                Keep(unfinished, Draft.serializer(), written.takeUnless { isClean })
            }) { draft ->
                unfinished.drop()
                val position = scene.moment.editing.nextPosition(draft.root.parentId)
                scene.actions.saveBranch(draft.put(draft.root.copy(position = position)).items, draft.removed)
                scene.go.back()
            }
        }
    }
}

private fun blank(
    scene: Scene,
    route: Route.Create,
): Draft {
    val today = scene.moment.today
    val goal = route.goalId?.let(scene.data.goals::get)
    val isLine = route.listId != null
    val item =
        Item(
            id = newId(),
            title = route.title,
            createdOn = today,
            parentId = route.listId,
            goalId = goal?.id,
            area = route.area?.let(Area::valueOf),
            schedule =
                Schedule(
                    date =
                        when (route.day) {
                            null -> today.takeIf { !isLine }
                            Route.NO_DAY -> null
                            else -> LocalDate.parse(route.day)
                        },
                    showBefore = scene.data.settings.showBefore,
                ),
        )
    return Draft(item.id, listOf(item))
}

@Composable
fun EditPage(route: Route.Edit) {
    val scene = scene
    val item = scene.data.items[route.itemId]
    if (item == null || item.deletedOn != null) return Gone()
    val parent = scene.data.parent(item)?.takeIf { !it.isList }
    val title = parent?.let { scene.text(R.string.step_in, it.title) } ?: scene.text(R.string.edit_deed)
    val head: @Composable () -> Unit = { Head(title, { scene.go.back() }, scene.text(R.string.back)) }
    val foot: @Composable () -> Unit = {
        Note(scene.text(R.string.edit_note), Modifier.padding(start = 4.dp, end = 4.dp, top = 14.dp))
        DeleteButton(if (parent == null) R.string.delete_deed else R.string.delete_step) {
            scene.actions.delete(item)
            scene.go.backFrom(item.id)
        }
    }
    DraftPage(
        Draft.of(scene.data, item),
        head,
        foot,
        scene.text(R.string.save),
        route.row?.let(SettingKey::valueOf),
        route.step,
    ) { draft ->
        val root = draft.root
        val isMoved = root.parentId != item.parentId
        val placed = if (isMoved) root.copy(position = scene.moment.editing.nextPosition(root.parentId)) else root
        scene.actions.saveBranch(draft.put(placed).items, draft.removed)
        scene.go.back()
    }
}

private val PATH = listSaver<List<String>, String>({ it }, { it.toList() })

private fun firstPath(
    draft: Draft,
    openStep: String?,
): List<String> =
    when (openStep) {
        null -> emptyList()
        Route.NEW -> listOf(draft.children(draft.rootId).last().id)
        else -> listOf(openStep)
    }

/** The draft of a deed; a step opens in place of it and returns to it, because nothing is stored yet. */
@Composable
private fun DraftPage(
    start: Draft,
    head: @Composable () -> Unit,
    foot: (@Composable () -> Unit)?,
    saveText: String,
    openRow: SettingKey? = null,
    openStep: String? = null,
    onChange: @Composable (Draft) -> Unit = {},
    onSave: (Draft) -> Unit,
) {
    val scene = scene
    var draft by rememberSaveable(stateSaver = Draft.SAVER) {
        mutableStateOf(
            if (openStep ==
                Route.NEW
            ) {
                start.put(newStep(start.root, start.children(start.rootId), scene.moment.today))
            } else {
                start
            },
        )
    }
    onChange(draft)
    // Coming back from a step finds the page where it was left, not at its beginning.
    val places = rememberSaveableStateHolder()
    // A goal created on the way is stored at once, because it can live without the deed.
    var goalFor by rememberSaveable { mutableStateOf<String?>(null) }
    val whose = goalFor
    if (whose != null) {
        val close = { goalFor = null }
        BackHandler(onBack = close)
        val top: @Composable () -> Unit = { Head(scene.text(R.string.new_goal), close, scene.text(R.string.back)) }
        val note = scene.text(R.string.goal_for_deed)
        NewGoalForm(top, draft.item(whose).area, note, R.string.goal_save_link) { goal ->
            draft = draft.put(draft.item(whose).copy(goalId = goal.id, goalAmount = null))
            close()
        }
    }
    var path by rememberSaveable(stateSaver = PATH) { mutableStateOf(firstPath(draft, openStep)) }
    val stepId = path.lastOrNull()?.takeIf(draft::has)
    val shownId = stepId ?: draft.rootId
    val leave = {
        val step = stepId?.let(draft::item)
        if (step != null && step.title.isBlank()) {
            // An empty step was opened by mistake; one with something inside is kept.
            draft =
                if (draft.isEmptyStep(
                        step.id,
                    )
                ) {
                    draft.remove(step.id)
                } else {
                    draft.put(step.copy(title = scene.text(R.string.unnamed)))
                }
        }
        path = path.dropLast(1)
    }
    // "Добавить день" on a page opens the step alone: "Готово" saves it and returns to that page.
    val isAlone = openStep != null && path.size == 1
    val back = { if (isAlone) scene.go.back() else leave() }
    if (whose != null) return
    BackHandler(stepId != null) { back() }
    places.SaveableStateProvider(shownId) {
        val button: @Composable () -> Unit = {
            if (stepId == null) {
                Button(
                    saveText,
                    Modifier.fillMaxWidth(),
                    enabled = draft.root.title.isNotBlank(),
                ) { onSave(draft.cleaned()) }
            } else {
                Button(
                    scene.text(R.string.done),
                    Modifier.fillMaxWidth(),
                    enabled =
                        !isAlone || !draft.isEmptyStep(stepId),
                ) {
                    leave()
                    if (isAlone) onSave(draft.cleaned())
                }
            }
        }
        Page(rememberScrollState(), foot = button) {
            val parent = stepId?.let { draft.item(it).parentId }?.let(draft::item)
            if (parent ==
                null
            ) {
                head()
            } else {
                Head(scene.text(R.string.step_in, parent.title), { back() }, scene.text(R.string.back))
            }
            val row = openRow.takeIf { stepId == null }
            DeedForm(draft, shownId, row, { goalFor = shownId }, { path = path + it }) { draft = it }
            if (stepId == null) {
                foot?.invoke()
            } else {
                Note(
                    scene.text(R.string.step_note, parent?.title.orEmpty()),
                    Modifier.padding(start = 4.dp, end = 4.dp, top = 14.dp),
                )
                DeleteButton(R.string.delete_step) {
                    draft = draft.remove(stepId)
                    path = path.dropLast(1)
                    if (isAlone) scene.go.back()
                }
            }
        }
    }
}

@Composable
fun Gone() =
    Page {
        val scene = scene
        Head("", { scene.go.back() }, scene.text(R.string.back))
        Note(scene.text(R.string.gone))
    }
