package com.stepwise.app.ui.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.stepwise.app.R
import com.stepwise.app.design.Card
import com.stepwise.app.design.Head
import com.stepwise.app.design.Icon
import com.stepwise.app.design.LinkRow
import com.stepwise.app.design.Note
import com.stepwise.app.design.Option
import com.stepwise.app.design.Section
import com.stepwise.app.design.SettingRow
import com.stepwise.app.design.Toggle
import com.stepwise.app.text.FormWords
import com.stepwise.app.ui.Page
import com.stepwise.app.ui.Route
import com.stepwise.app.ui.parts.TurnedOff
import com.stepwise.app.ui.scene
import com.stepwise.domain.model.ThemeMode
import kotlinx.datetime.DayOfWeek

/** Every change is saved at once; one row is open at a time. */
@Composable
fun SettingsPage() =
    Page {
        val scene = scene
        val settings = scene.data.settings
        val actions = scene.actions
        var opened by rememberSaveable { mutableStateOf("") }
        val turn = { name: String -> opened = if (opened == name) "" else name }
        Head(scene.text(R.string.settings), { scene.go.back() }, scene.text(R.string.back))
        Section(scene.text(R.string.set_remind_title))
        Card {
            Toggle(scene.text(R.string.set_remind), settings.remind, icon = Icon.Bell, side = 14.dp) {
                actions.settings { copy(remind = it) }
            }
            if (settings.remind) TurnedOff(Modifier.padding(start = 14.dp, end = 14.dp, bottom = 12.dp))
        }
        Card(Modifier.padding(top = 12.dp)) {
            LinkRow(Icon.Info, scene.text(R.string.how), first = true) { scene.go.to(Route.HowTo) }
        }
        Section(scene.text(R.string.set_new))
        Card {
            val note = scene.text(R.string.set_ask_note)
            Toggle(scene.text(R.string.set_ask), settings.ask, note, Icon.Clock, side = 14.dp) {
                actions.settings { copy(ask = it) }
            }
            Choice(
                Icon.Flag,
                R.string.set_show,
                R.array.show_before,
                R.array.set_show_values,
                FormWords.SHOW_BEFORE.indexOf(settings.showBefore).coerceAtLeast(0),
                opened == "show",
                { turn("show") },
            ) { actions.settings { copy(showBefore = FormWords.SHOW_BEFORE[it]) } }
        }
        Note(scene.text(R.string.set_new_note), Modifier.padding(start = 4.dp, end = 4.dp, top = 8.dp))
        Section(scene.text(R.string.set_view))
        Card {
            Choice(
                Icon.Sun,
                R.string.set_theme,
                R.array.themes,
                R.array.themes,
                settings.theme.ordinal,
                opened == "theme",
                { turn("theme") },
                isFirst = true,
            ) { actions.settings { copy(theme = ThemeMode.entries[it]) } }
            Choice(
                Icon.Calendar,
                R.string.set_week,
                R.array.week_starts,
                R.array.week_start_values,
                if (settings.firstDayOfWeek == DayOfWeek.SUNDAY) 1 else 0,
                opened == "week",
                { turn("week") },
            ) { actions.settings { copy(firstDayOfWeek = if (it == 1) DayOfWeek.SUNDAY else DayOfWeek.MONDAY) } }
            Language(opened == "language") { turn("language") }
        }
        Section(scene.text(R.string.set_data))
        Card {
            val put = archived(scene).size
            LinkRow(Icon.Box, scene.text(R.string.archive), if (put > 0) put.toString() else "", first = true) {
                scene.go.to(Route.Archive)
            }
            SaveCopy(opened == "save") { turn("save") }
            LoadCopy(opened == "load") { turn("load") }
        }
    }

@Composable
private fun Choice(
    icon: Icon,
    name: Int,
    options: Int,
    values: Int,
    picked: Int,
    isOpen: Boolean,
    onTurn: () -> Unit,
    isFirst: Boolean = false,
    onPick: (Int) -> Unit,
) = SettingRow(icon, scene.text(name), scene.words.array(values)[picked], isOpen, isFirst, onTap = onTurn) {
    Column {
        scene.words.array(options).forEachIndexed { at, text ->
            Option(text, at == picked, at == 0, onTap = { onPick(at) })
        }
    }
}

/** Languages are written in themselves, so everyone finds their own. A new one is a line here and its texts. */
private val LANGUAGES = listOf("ru" to "Русский", "en" to "English")

@Composable
private fun Language(
    isOpen: Boolean,
    onTurn: () -> Unit,
) {
    val scene = scene
    val language = scene.data.settings.language
    val asPhone = scene.text(R.string.set_as_phone)
    val name = LANGUAGES.firstOrNull { it.first == language }?.second ?: asPhone
    SettingRow(Icon.Book, scene.text(R.string.set_language), name, isOpen, onTap = onTurn) {
        Column {
            Option(asPhone, language == null, true, onTap = { scene.actions.settings { copy(language = null) } })
            LANGUAGES.forEach { (tag, own) ->
                Option(own, language == tag, onTap = { scene.actions.settings { copy(language = tag) } })
            }
            Note(scene.text(R.string.set_language_note), Modifier.padding(top = 8.dp))
        }
    }
}
