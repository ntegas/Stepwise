package com.stepwise.app.ui.parts

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import com.stepwise.app.R
import com.stepwise.app.design.Card
import com.stepwise.app.design.Divider
import com.stepwise.app.design.Fold
import com.stepwise.app.design.Icon
import com.stepwise.app.design.IconButton
import com.stepwise.app.design.Note
import com.stepwise.app.design.Section
import com.stepwise.app.design.Txt
import com.stepwise.app.design.W600
import com.stepwise.app.design.colors
import com.stepwise.app.design.tap
import com.stepwise.app.design.textStyle
import com.stepwise.app.ui.scene
import com.stepwise.domain.engine.Editing

/** What stands in the editor of lines: the rows, and the text not added yet. */
class LinesState(
    rows: List<String> = emptyList(),
    text: String = "",
) {
    var rows by mutableStateOf(rows)
    var text by mutableStateOf(text)
    private var before by mutableStateOf<List<String>?>(null)
    var added by mutableIntStateOf(0)
        private set

    /** A line typed but not added yet counts too: nobody has to press ＋ before saving. */
    val all: List<String> get() = (rows + Editing.linesOf(text)).map { it.trim() }.filter { it.isNotEmpty() }

    fun type(next: String) {
        text = next
        if ('\n' in next) add()
    }

    fun add() {
        val lines = Editing.linesOf(text)
        text = ""
        if (lines.isEmpty()) return
        before = rows
        rows = rows + lines
        added = lines.size
    }

    fun edit(next: List<String>) {
        rows = next
        added = 0
    }

    fun undo() {
        before?.let(::edit)
    }

    companion object {
        val SAVER = listSaver<LinesState, String>({ listOf(it.text) + it.rows }, { LinesState(it.drop(1), it.first()) })
    }
}

@Composable
fun rememberLines(rows: List<String> = emptyList()): LinesState =
    rememberSaveable(saver = LinesState.SAVER) { LinesState(rows) }

private const val FIRST_SHOWN = 60

/** Many lines at once: each line of the text is one deed or one stage. */
@Composable
fun LinesEditor(
    state: LinesState,
    isStages: Boolean = false,
) = Column {
    val scene = scene
    var isHelp by rememberSaveable { mutableStateOf(false) }
    val title = if (isStages) R.string.stages else R.string.lines
    val counted = if (isStages) R.string.stages_count else R.string.lines_count
    Section(if (state.rows.isEmpty()) scene.text(title) else scene.text(counted, state.rows.size)) {
        IconButton(Icon.Info, scene.text(R.string.how), color = colors.accent) { isHelp = !isHelp }
    }
    Fold(isHelp) {
        Card(Modifier.padding(bottom = 10.dp), PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 16.dp)) {
            Explained(if (isStages) R.array.info_stages else R.array.info_lines)
        }
    }
    if (state.rows.isNotEmpty()) Rows(state)
    AddField(state.text, scene.text(if (isStages) R.string.add_stage else R.string.add_deed), state::type, state::add)
    if (state.added > 1) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) {
            Txt(scene.text(R.string.lines_added, state.added), size = 15, color = colors.second)
            Box(Modifier.heightIn(min = 44.dp).tap(onTap = state::undo), Alignment.Center) {
                Txt(scene.text(R.string.lines_undo), size = 15, weight = W600, color = colors.accent)
            }
        }
    } else {
        Note(
            scene.text(if (isStages) R.string.stages_rule else R.string.lines_rule),
            Modifier.padding(start = 4.dp, end = 4.dp, top = 8.dp),
        )
    }
}

@Composable
private fun Rows(state: LinesState) {
    val scene = scene
    Card(Modifier.padding(bottom = 10.dp)) {
        Column(Modifier.heightIn(max = 189.dp).verticalScroll(rememberScrollState())) {
            state.rows.take(FIRST_SHOWN).forEachIndexed { at, line ->
                if (at > 0) Divider()
                Row(Modifier.fillMaxWidth().heightIn(min = 47.dp), verticalAlignment = Alignment.CenterVertically) {
                    val label = scene.text(R.string.line_edit, line)
                    BasicTextField(
                        line,
                        { next ->
                            state.edit(
                                state.rows.mapIndexed { index, old ->
                                    if (index ==
                                        at
                                    ) {
                                        next.replace('\n', ' ')
                                    } else {
                                        old
                                    }
                                },
                            )
                        },
                        Modifier.weight(1f).padding(horizontal = 16.dp, vertical = 11.dp).semantics {
                            contentDescription =
                                label
                        },
                        textStyle = textStyle(16),
                        cursorBrush = SolidColor(colors.accent),
                    )
                    IconButton(
                        Icon.Close,
                        scene.text(R.string.line_remove, line),
                        color = colors.second,
                        size = 20.dp,
                    ) {
                        state.edit(state.rows.filterIndexed { index, _ -> index != at })
                    }
                }
            }
            val hidden = state.rows.size - FIRST_SHOWN
            if (hidden > 0) Note("+ $hidden", Modifier.padding(horizontal = 16.dp, vertical = 12.dp))
        }
    }
}

/** A field that adds a line with Enter or ＋; a pasted text is split into lines at once. */
@Composable
private fun AddField(
    text: String,
    hint: String,
    onType: (String) -> Unit,
    onAdd: () -> Unit,
) = Row(
    Modifier
        .fillMaxWidth()
        .heightIn(min = 54.dp)
        .clip(RoundedCornerShape(16.dp))
        .background(colors.card)
        .border(1.5.dp, colors.outline, RoundedCornerShape(16.dp))
        .padding(start = 14.dp, end = 5.dp),
    Arrangement.spacedBy(6.dp),
    Alignment.CenterVertically,
) {
    LineInput(text, hint, onType, onAdd, Modifier.weight(1f))
    val label = scene.text(R.string.add)
    Box(
        Modifier
            .size(44.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(colors.soft)
            .tap(onTap = onAdd)
            .semantics { contentDescription = label },
        Alignment.Center,
    ) { Icon(Icon.Plus, color = colors.accent) }
}

@Composable
private fun LineInput(
    text: String,
    hint: String,
    onType: (String) -> Unit,
    onAdd: () -> Unit,
    modifier: Modifier,
) = BasicTextField(
    value = text,
    onValueChange = onType,
    modifier = modifier.semantics { contentDescription = hint },
    textStyle = textStyle(17),
    cursorBrush = SolidColor(colors.accent),
    keyboardOptions = KeyboardOptions(KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
    keyboardActions = KeyboardActions { onAdd() },
    maxLines = 3,
    decorationBox = { field ->
        Box(Modifier.padding(vertical = 13.dp)) {
            if (text.isEmpty()) Txt(hint, size = 17, color = colors.second, maxLines = 1)
            field()
        }
    },
)

/** "Добавить дело" at the bottom of a list; the calendar opens the full form with the same text. */
@Composable
fun AddBar(
    onAdd: (String) -> Unit,
    onForm: (String) -> Unit,
) {
    val scene = scene
    var text by rememberSaveable { mutableStateOf("") }
    val send = { all: String ->
        text = ""
        if (all.isNotBlank()) onAdd(all)
    }
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 54.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(colors.card)
            .border(1.5.dp, colors.outline, RoundedCornerShape(16.dp))
            .padding(start = 3.dp, end = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(Icon.Plus, scene.text(R.string.add), color = colors.accent) { send(text) }
        LineInput(text, scene.text(R.string.add_deed), {
            if ('\n' in
                it
            ) {
                send(it)
            } else {
                text = it
            }
        }, { send(text) }, Modifier.weight(1f))
        IconButton(Icon.Calendar, scene.text(R.string.give_date), color = colors.second) {
            val typed = text
            text = ""
            onForm(typed)
        }
    }
}
