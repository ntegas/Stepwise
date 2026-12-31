package com.stepwise.app.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.stepwise.app.R
import com.stepwise.app.design.Button
import com.stepwise.app.design.Card
import com.stepwise.app.design.Chevron
import com.stepwise.app.design.Divider
import com.stepwise.app.design.Fold
import com.stepwise.app.design.Head
import com.stepwise.app.design.Icon
import com.stepwise.app.design.LinkRow
import com.stepwise.app.design.Ring
import com.stepwise.app.design.Section
import com.stepwise.app.design.Txt
import com.stepwise.app.design.W500
import com.stepwise.app.design.choice
import com.stepwise.app.design.colors
import com.stepwise.app.design.tap
import com.stepwise.app.text.Under
import com.stepwise.app.ui.Page
import com.stepwise.app.ui.Route
import com.stepwise.app.ui.parts.DragList
import com.stepwise.app.ui.parts.Explained
import com.stepwise.app.ui.parts.RowName
import com.stepwise.app.ui.scene
import com.stepwise.domain.model.MarkState

/** In the order of [R.array.how_topics]. */
private val TOPICS =
    listOf(
        R.array.info_lines,
        R.array.info_lists,
        R.array.info_show,
        R.array.info_time,
        R.array.info_timer,
        R.array.info_repeat,
        R.array.info_link,
        R.array.info_goal,
    )

@Composable
fun HowToPage() =
    Page {
        val scene = scene
        var opened by rememberSaveable { mutableIntStateOf(0) }
        Head(scene.text(R.string.how), { scene.go.back() }, scene.text(R.string.back))
        Card { LinkRow(Icon.Check, scene.text(R.string.how_marks), first = true) { scene.go.to(Route.HowToMark) } }
        Card(Modifier.padding(top = 12.dp)) {
            scene.words.array(R.array.how_topics).forEachIndexed { at, name ->
                if (at > 0) Divider()
                val isOpen = at == opened
                Row(
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = 54.dp)
                        .choice(isOpen, Role.DropdownList) { opened = if (isOpen) -1 else at }
                        .padding(horizontal = 16.dp),
                    Arrangement.spacedBy(12.dp),
                    Alignment.CenterVertically,
                ) {
                    Txt(name, Modifier.weight(1f), weight = W500)
                    Chevron(isOpen)
                }
                Fold(isOpen) {
                    Box(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 16.dp)) { Explained(TOPICS[at]) }
                }
            }
        }
    }

/** The three taps and dragging, with two deeds to try it on; nothing here is stored. */
@Composable
fun HowToMarkPage() =
    Page {
        val scene = scene
        Head(scene.text(R.string.how_marks), { scene.go.back() }, scene.text(R.string.back))
        Card {
            Rule(R.string.how_tap1, R.string.how_tap1_text, true) { Ring(MarkState.DONE, 30.dp) }
            Rule(R.string.how_tap2, R.string.how_tap2_text) { Ring(MarkState.PARTIAL, 30.dp) }
            Rule(R.string.how_tap3, R.string.how_tap3_text) { Ring(null, 30.dp) }
            Rule(R.string.how_drag, R.string.how_drag_text) { Icon(Icon.UpDown, size = 26.dp, color = colors.accent) }
        }
        Section(scene.text(R.string.how_try))
        val samples = scene.words.array(R.array.how_samples).toList()
        var order by remember { mutableStateOf(samples) }
        val states = remember { mutableStateMapOf<String, MarkState>() }
        Card {
            DragList(order, { it }, { order = it }) { name, isFirst ->
                Column {
                    if (!isFirst) Divider()
                    Sample(name, states[name]) {
                        when (states[name]) {
                            null -> states[name] = MarkState.DONE
                            MarkState.DONE -> states[name] = MarkState.PARTIAL
                            MarkState.PARTIAL -> states.remove(name)
                        }
                    }
                }
            }
        }
        Button(scene.text(R.string.how_ok), Modifier.fillMaxWidth().padding(top = 14.dp)) { scene.go.back() }
    }

@Composable
private fun Rule(
    name: Int,
    text: Int,
    isFirst: Boolean = false,
    picture: @Composable () -> Unit,
) = Column {
    if (!isFirst) Divider()
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
        Arrangement.spacedBy(14.dp),
        Alignment.CenterVertically,
    ) {
        Box(Modifier.width(30.dp), Alignment.Center) { picture() }
        Column {
            Txt(scene.text(name), size = 17, weight = W500)
            Txt(scene.text(text), size = 15, color = colors.second)
        }
    }
}

@Composable
private fun Sample(
    name: String,
    state: MarkState?,
    onMark: () -> Unit,
) = Row(
    Modifier.fillMaxWidth().heightIn(min = 64.dp).padding(horizontal = 6.dp),
    Arrangement.spacedBy(4.dp),
    Alignment.CenterVertically,
) {
    val label = "$name: ${scene.lineWords.state(state)}"
    Box(
        Modifier
            .size(44.dp)
            .clip(CircleShape)
            .tap(onTap = onMark)
            .semantics { contentDescription = label },
        Alignment.Center,
    ) { Ring(state) }
    RowName(name, Under(""), isStep = false, isDone = state == MarkState.DONE, Modifier.weight(1f), onMark)
}
