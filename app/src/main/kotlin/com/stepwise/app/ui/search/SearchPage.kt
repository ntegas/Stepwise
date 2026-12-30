package com.stepwise.app.ui.search

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.stepwise.app.R
import com.stepwise.app.design.Button
import com.stepwise.app.design.Card
import com.stepwise.app.design.Chips
import com.stepwise.app.design.Divider
import com.stepwise.app.design.Empty
import com.stepwise.app.design.Icon
import com.stepwise.app.design.IconButton
import com.stepwise.app.design.Note
import com.stepwise.app.design.Section
import com.stepwise.app.design.Txt
import com.stepwise.app.design.W500
import com.stepwise.app.design.W700
import com.stepwise.app.design.colors
import com.stepwise.app.design.tap
import com.stepwise.app.design.textStyle
import com.stepwise.app.ui.Page
import com.stepwise.app.ui.Route
import com.stepwise.app.ui.Scene
import com.stepwise.app.ui.goals.stateOf
import com.stepwise.app.ui.lists.More
import com.stepwise.app.ui.lists.PORTION
import com.stepwise.app.ui.lists.bigNote
import com.stepwise.app.ui.scene
import com.stepwise.domain.engine.Progress
import com.stepwise.domain.engine.Search
import com.stepwise.domain.model.Item
import com.stepwise.domain.model.Keys
import com.stepwise.domain.model.Repeat

private const val DEEDS = 1
private const val LISTS = 2
private const val GOALS = 3
private const val MAX_QUESTION = 100

/** Everything there is at once, and what fits while a word is being typed. */
@Composable
fun SearchPage() {
    val scene = scene
    var question by rememberSaveable { mutableStateOf("") }
    var kind by rememberSaveable { mutableIntStateOf(0) }
    val found = remember(scene.data, question) { Search(scene.data).find(question) }
    val progress = remember(scene.data) { Progress(scene.data) }
    val deeds = if (kind == 0 || kind == DEEDS) found.deeds else emptyList()
    val lists = if (kind == 0 || kind == LISTS) found.lists else emptyList()
    val goals = if (kind == 0 || kind == GOALS) found.goals else emptyList()
    Page {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(Icon.Back, scene.text(R.string.back)) { scene.go.back() }
            QuestionField(question, Modifier.weight(1f)) { question = it }
        }
        val kinds = scene.words.array(R.array.search_kinds)
        Chips(kinds.toList(), { it == kind }, Modifier.padding(top = 12.dp), onCard = false) { kind = it }
        if (deeds.isEmpty() && lists.isEmpty() && goals.isEmpty()) {
            if (found.isEmpty) Nothing(question) else Elsewhere { kind = 0 }
        }
        Group(kinds[DEEDS], deeds, question) { item ->
            val icon = if (scene.data.parent(item)?.isList == false) Icon.Steps else Icon.Check
            Hit(icon, item.title, placeOf(scene, item)) { scene.go.open(scene.data, item) }
        }
        Group(kinds[LISTS], lists, question) { item ->
            Hit(Icon.List, item.title, bigNote(scene, item)) { scene.go.open(scene.data, item) }
        }
        Group(kinds[GOALS], goals, question) { goal ->
            Hit(Icon.Goal, goal.title, stateOf(scene, progress.of(goal))) { scene.go.to(Route.GoalPage(goal.id)) }
        }
    }
}

private class Hit(
    val icon: Icon,
    val name: String,
    val note: String,
    val onOpen: () -> Unit,
)

/** Where a deed is or when it comes. */
private fun placeOf(
    scene: Scene,
    item: Item,
): String {
    val parent = scene.data.parent(item)
    return when {
        parent != null && !parent.isList ->
            scene.text(if (parent.schedule.repeat is Repeat.Circle) R.string.day_of else R.string.step_of, parent.title)
        scene.data.isClosed(item) -> {
            val day = checkNotNull(scene.data.mark(item.id, Keys.ONCE)).day
            scene.text(R.string.search_done, scene.words.near(day, scene.moment.today))
        }
        parent != null -> scene.text(R.string.in_list, parent.title)
        else ->
            scene.lineWords
                .inList(item, scene.moment.planner)
                .text
                .ifEmpty { scene.text(R.string.without_date) }
    }
}

/** The chosen kind has nothing, the others do. */
@Composable
private fun Elsewhere(onAll: () -> Unit) {
    val scene = scene
    Empty(Icon.Search, scene.text(R.string.search_none), scene.text(R.string.search_elsewhere), top = 60) {
        Button(scene.text(R.string.search_show_all), onTap = onAll)
    }
}

@Composable
private fun Nothing(question: String) {
    val scene = scene
    val name = question.trim()
    if (name.isEmpty()) {
        Empty(Icon.Search, scene.text(R.string.search_empty), scene.text(R.string.search_empty_text), top = 60)
        return
    }
    Empty(Icon.Search, scene.text(R.string.search_none), scene.text(R.string.search_none_text), top = 60) {
        Button(scene.text(R.string.search_create, name)) { scene.go.to(Route.Create(title = name)) }
    }
}

@Composable
private fun <T> Group(
    title: String,
    all: List<T>,
    question: String,
    hit: (T) -> Hit,
) {
    if (all.isEmpty()) return
    var limit by rememberSaveable(question) { mutableIntStateOf(PORTION) }
    Section(title)
    Card { all.take(limit).forEachIndexed { at, each -> HitRow(hit(each), question, at == 0) } }
    More(all.size - limit) { limit += PORTION }
}

@Composable
private fun HitRow(
    hit: Hit,
    question: String,
    isFirst: Boolean,
) = Column {
    if (!isFirst) Divider()
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 58.dp)
            .tap(onTap = hit.onOpen)
            .padding(horizontal = 14.dp, vertical = 6.dp),
        Arrangement.spacedBy(12.dp),
        Alignment.CenterVertically,
    ) {
        Icon(hit.icon, size = 21.dp, color = colors.accent)
        Column(Modifier.weight(1f)) {
            val accent = colors.accent
            val place = Search.place(hit.name, question)
            val name =
                buildAnnotatedString {
                    append(hit.name)
                    if (place != null) addStyle(SpanStyle(accent, fontWeight = W700), place.first, place.last + 1)
                }
            Txt(name, weight = W500)
            if (hit.note.isNotEmpty()) Note(hit.note, Modifier.padding(top = 2.dp))
        }
        Icon(Icon.Next, size = 16.dp, color = colors.second)
    }
}

@Composable
private fun QuestionField(
    question: String,
    modifier: Modifier,
    onChange: (String) -> Unit,
) {
    val scene = scene
    val focus = LocalFocusManager.current
    val here = remember { FocusRequester() }
    var isShown by rememberSaveable { mutableStateOf(false) }
    // The keyboard opens the first time only: coming back from a result keeps the results in sight.
    LaunchedEffect(Unit) {
        if (!isShown) here.requestFocus()
        isShown = true
    }
    val label = scene.text(R.string.search)
    BasicTextField(
        question,
        { onChange(it.take(MAX_QUESTION)) },
        modifier.focusRequester(here).semantics { contentDescription = label },
        textStyle = textStyle(17, W500),
        cursorBrush = SolidColor(colors.accent),
        singleLine = true,
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions { focus.clearFocus() },
        decorationBox = { field ->
            Row(
                Modifier
                    .height(50.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(colors.card)
                    .border(1.5.dp, colors.accent, RoundedCornerShape(16.dp))
                    .padding(start = 14.dp, end = 4.dp),
                Arrangement.spacedBy(10.dp),
                Alignment.CenterVertically,
            ) {
                Icon(Icon.Search, size = 20.dp, color = colors.second)
                Box(Modifier.weight(1f)) {
                    if (question.isEmpty()) Txt(scene.text(R.string.search_hint), size = 17, color = colors.second)
                    field()
                }
                if (question.isNotEmpty()) {
                    IconButton(
                        Icon.Close,
                        scene.text(R.string.search_clear),
                        color = colors.second,
                        size = 20.dp,
                    ) { onChange("") }
                }
            }
        },
    )
}
