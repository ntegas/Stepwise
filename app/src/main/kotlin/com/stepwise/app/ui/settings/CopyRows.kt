package com.stepwise.app.ui.settings

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.stepwise.app.CopyFile
import com.stepwise.app.R
import com.stepwise.app.design.Button
import com.stepwise.app.design.ButtonKind
import com.stepwise.app.design.Icon
import com.stepwise.app.design.Note
import com.stepwise.app.design.SettingRow
import com.stepwise.app.design.Txt
import com.stepwise.app.design.W500
import com.stepwise.app.design.W600
import com.stepwise.app.design.colors
import com.stepwise.app.text.Words
import com.stepwise.app.ui.Tab
import com.stepwise.app.ui.scene
import com.stepwise.domain.Backup
import com.stepwise.domain.model.Change
import com.stepwise.domain.model.Goal
import com.stepwise.domain.model.Item
import com.stepwise.domain.model.Mark
import com.stepwise.domain.model.Record
import kotlinx.coroutines.launch
import kotlinx.datetime.toLocalDateTime

private const val MIME = "application/json"

@Composable
private fun rememberCopyFile(): CopyFile {
    val context = LocalContext.current
    val model = scene.model
    return remember(model) { CopyFile(model, context.applicationContext.contentResolver) }
}

@Composable
fun SaveCopy(
    isOpen: Boolean,
    onTurn: () -> Unit,
) {
    val scene = scene
    val file = rememberCopyFile()
    val scope = rememberCoroutineScope()
    var isSaved by rememberSaveable { mutableStateOf<Boolean?>(null) }
    val pick =
        rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(MIME)) { place ->
            if (place != null) scope.launch { isSaved = file.save(place) }
        }
    SettingRow(Icon.Copy, scene.text(R.string.copy_save), "", isOpen, onTap = onTurn) {
        Column {
            Txt(scene.text(R.string.copy_save_text), Modifier.padding(bottom = 12.dp), 15, color = colors.second)
            when (isSaved) {
                true -> Done(scene.text(R.string.copy_saved))
                false ->
                    Txt(
                        scene.text(R.string.copy_save_failed),
                        Modifier.padding(bottom = 12.dp),
                        15,
                        W500,
                        colors.warn,
                    )
                null -> Unit
            }
            val name = scene.text(R.string.copy_title, scene.words.fullDate(scene.moment.today))
            Button(scene.text(R.string.copy_save_button), Modifier.fillMaxWidth(), ButtonKind.SOFT, height = 48.dp) {
                pick.launch("$name.json")
            }
        }
    }
}

@Composable
private fun Done(text: String) =
    Row(
        Modifier.padding(bottom = 10.dp),
        Arrangement.spacedBy(10.dp),
        Alignment.CenterVertically,
    ) {
        Icon(Icon.Check, size = 22.dp, color = colors.accent)
        Txt(text, weight = W600)
    }

@Composable
fun LoadCopy(
    isOpen: Boolean,
    onTurn: () -> Unit,
) {
    val scene = scene
    val copy = rememberCopyFile()
    val scope = rememberCoroutineScope()
    var file by remember { mutableStateOf<Backup.File?>(null) }
    var isBad by rememberSaveable { mutableStateOf(false) }
    var added by rememberSaveable { mutableStateOf<String?>(null) }
    val pick =
        rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { place ->
            if (place != null) {
                scope.launch {
                    file = copy.read(place)
                    isBad = file == null
                    added = null
                }
            }
        }
    // Some phones don't know the type of the file, so every file can be chosen and a wrong one is told.
    val choose = { pick.launch(arrayOf("*/*")) }
    SettingRow(Icon.Repeat, scene.text(R.string.copy_load), "", isOpen, onTap = onTurn) {
        val ready = file
        val result = added
        Column {
            when {
                result != null -> {
                    Done(scene.text(R.string.copy_loaded))
                    Txt(result, Modifier.padding(bottom = 12.dp), 15, color = colors.second)
                    Button(scene.text(R.string.open_today), Modifier.fillMaxWidth(), ButtonKind.SOFT, height = 48.dp) {
                        scene.go.tab(Tab.TODAY)
                    }
                }
                isBad -> {
                    Txt(scene.text(R.string.copy_bad), Modifier.padding(bottom = 12.dp), 15, W500, colors.warn)
                    Button(
                        scene.text(R.string.copy_pick_other),
                        Modifier.fillMaxWidth(),
                        ButtonKind.SOFT,
                        height = 48.dp,
                        onTap = choose,
                    )
                }
                ready != null ->
                    Ready(ready, choose) {
                        val changes = Backup.merge(scene.data, ready)
                        file = null
                        scene.actions.load(ready)
                        scope.launch {
                            scene.model.settled()
                            // The strip above the panel says when the phone could not save.
                            if (scene.model.failed.value == null) added = textOf(scene.words, changes) else file = ready
                        }
                    }
                else -> {
                    Txt(
                        scene.text(R.string.copy_load_text),
                        Modifier.padding(bottom = 12.dp),
                        15,
                        color = colors.second,
                    )
                    Button(
                        scene.text(R.string.copy_pick),
                        Modifier.fillMaxWidth(),
                        ButtonKind.SOFT,
                        height = 48.dp,
                        onTap = choose,
                    )
                }
            }
        }
    }
}

/** What the chosen file holds, before anything is added. */
@Composable
fun Ready(
    file: Backup.File,
    onOther: () -> Unit,
    onLoad: () -> Unit,
) = Column {
    val scene = scene
    val today = scene.moment.today
    Row(
        Modifier
            .padding(bottom = 12.dp)
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(colors.back)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        Arrangement.spacedBy(12.dp),
        Alignment.CenterVertically,
    ) {
        Icon(Icon.Copy, size = 22.dp, color = colors.accent)
        Column(Modifier.weight(1f)) {
            val day = file.savedAt?.toLocalDateTime(scene.moment.zone)?.date
            val name =
                day?.let { scene.text(R.string.copy_title, scene.words.fullDate(it)) } ?: scene.text(R.string.app_name)
            Txt(name, weight = W500)
            val since = file.records.filterIsInstance<Mark>().minOfOrNull { it.day }
            val history = since?.let { scene.text(R.string.copy_since, scene.words.date(it, today)) }
            Note((countsOf(scene.words, file.records) + listOfNotNull(history)).joinToString(", "))
        }
    }
    Txt(scene.text(R.string.copy_load_rule), Modifier.padding(bottom = 12.dp), 15, color = colors.second)
    Button(scene.text(R.string.copy_load_button), Modifier.fillMaxWidth(), height = 48.dp, onTap = onLoad)
    Button(
        scene.text(R.string.copy_pick_other),
        Modifier.fillMaxWidth().padding(top = 4.dp),
        ButtonKind.GHOST,
        height = 44.dp,
        onTap = onOther,
    )
}

private fun countsOf(
    words: Words,
    records: List<Record>,
): List<String> {
    val items = records.filterIsInstance<Item>().filter { it.deletedOn == null }
    val (lists, deeds) = items.partition { it.isList }
    val goals = records.filterIsInstance<Goal>().count { it.deletedOn == null }
    return listOfNotNull(
        words.count(R.plurals.deeds, deeds.size).takeIf { deeds.isNotEmpty() },
        words.count(R.plurals.copy_lists, lists.size).takeIf { lists.isNotEmpty() },
        words.count(R.plurals.goals_count, goals).takeIf { goals > 0 },
    )
}

private fun textOf(
    words: Words,
    changes: List<Change>,
): String {
    val records = changes.mapNotNull { (it as? Change.Put)?.record }
    val marks = records.count { it is Mark }
    val parts = countsOf(words, records) + listOfNotNull(words.count(R.plurals.copy_marks, marks).takeIf { marks > 0 })
    return if (parts.isEmpty()) {
        words.get(
            R.string.copy_nothing,
        )
    } else {
        words.get(R.string.copy_added, parts.joinToString(", "))
    }
}
