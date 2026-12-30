package com.stepwise.app.ui.settings

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.stepwise.app.R
import com.stepwise.app.RowRef
import com.stepwise.app.design.Button
import com.stepwise.app.design.ButtonKind
import com.stepwise.app.design.Chips
import com.stepwise.app.design.Head
import com.stepwise.app.design.Icon
import com.stepwise.app.design.Title
import com.stepwise.app.design.Txt
import com.stepwise.app.design.colors
import com.stepwise.app.newId
import com.stepwise.app.phone.Door
import com.stepwise.app.ui.parts.NameField
import com.stepwise.app.ui.scene
import com.stepwise.domain.engine.plusDays
import com.stepwise.domain.model.Item
import com.stepwise.domain.model.Keys
import com.stepwise.domain.model.Mark
import com.stepwise.domain.model.Schedule

/** The first start: what the app is for and the first deed. It never comes back. */
@Composable
fun WelcomePages() {
    var isStarted by rememberSaveable { mutableStateOf(false) }
    Box(Modifier.fillMaxSize().background(colors.back).safeDrawingPadding(), Alignment.TopCenter) {
        Column(Modifier.widthIn(max = 640.dp).fillMaxSize().padding(horizontal = 16.dp, vertical = 10.dp)) {
            if (isStarted) {
                BackHandler { isStarted = false }
                FirstDeed { isStarted = false }
            } else {
                Welcome { isStarted = true }
            }
        }
    }
}

@Composable
private fun androidx.compose.foundation.layout.ColumnScope.Welcome(onStart: () -> Unit) {
    val scene = scene
    Column(
        Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(start = 8.dp, end = 8.dp, top = 130.dp),
        Arrangement.spacedBy(16.dp),
    ) {
        Box(Modifier.size(72.dp).clip(RoundedCornerShape(22.dp)).background(colors.accent), Alignment.Center) {
            Icon(Icon.Steps, size = 44.dp, color = colors.onAccent, weight = 3f)
        }
        Title(scene.text(R.string.app_name))
        Txt(scene.text(R.string.welcome_text), Modifier.widthIn(max = 310.dp), 18, color = colors.second)
    }
    Button(scene.text(R.string.welcome_start), Modifier.fillMaxWidth().padding(vertical = 14.dp), onTap = onStart)
}

@Composable
private fun androidx.compose.foundation.layout.ColumnScope.FirstDeed(onBack: () -> Unit) {
    val scene = scene
    var title by rememberSaveable { mutableStateOf("") }
    var day by rememberSaveable { mutableIntStateOf(0) }
    Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
        Head("", onBack, scene.text(R.string.back))
        Title(scene.text(R.string.first_title), Modifier.padding(vertical = 8.dp))
        Txt(scene.text(R.string.first_text), Modifier.padding(bottom = 20.dp), color = colors.second)
        NameField(
            title,
            label = scene.text(R.string.first_label),
            hint = scene.text(R.string.first_hint),
        ) { title = it }
        Chips(
            scene.words.array(R.array.first_when).toList(),
            { it == day },
            Modifier.padding(top = 14.dp),
            onCard = false,
        ) {
            day = it
        }
    }
    Spacer(Modifier.height(12.dp))
    Button(scene.text(R.string.add), Modifier.fillMaxWidth(), enabled = title.isNotBlank()) {
        val today = scene.moment.today
        val date = listOf(today, today.plusDays(1), null)[day]
        val schedule = Schedule(date, showBefore = scene.data.settings.showBefore)
        val item = Item(newId(), title.trim(), today, schedule = schedule)
        scene.actions.welcome(item)
        // Today does not show a deed for another day, so its own page tells where it is.
        if (day != 0) scene.model.enter(Door.Open(RowRef(item.id, Keys.ONCE, Mark.idOf(item.id, Keys.ONCE), today)))
    }
    Button(scene.text(R.string.first_skip), Modifier.fillMaxWidth().padding(vertical = 6.dp), ButtonKind.GHOST) {
        scene.actions.welcome(null)
    }
}
