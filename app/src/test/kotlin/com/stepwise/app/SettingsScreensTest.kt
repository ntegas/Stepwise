package com.stepwise.app

import android.net.Uri
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import com.stepwise.app.ui.Route
import com.stepwise.domain.model.Settings
import com.stepwise.domain.model.ThemeMode
import kotlinx.coroutines.runBlocking
import kotlinx.datetime.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** Settings, the archive, search and the first start. */
class SettingsScreensTest : Screens() {
    private val putAway =
        Sample.all.map { record ->
            if (record is com.stepwise.domain.model.Item && record.id in setOf("jog", "home")) {
                record.copy(archivedOn = LocalDate(2026, 12, 1))
            } else {
                record
            }
        }

    @Test
    fun settings() {
        val model = open(Route.Settings, putAway)
        shoot("Settings")
        tap("Тема")
        shoot("ThemePick")
        tap("Тёмная")
        screen.waitUntil {
            model.data.value!!
                .settings.theme == ThemeMode.DARK
        }
        shoot("SettingsDark")
        tap("Язык")
        shoot("LangPick")
        tap("English")
        screen.waitUntil {
            model.data.value!!
                .settings.language == "en"
        }
        shoot("SettingsEnglish")
    }

    @Test
    fun copies() {
        open(Route.Settings, putAway)
        tap("Сохранить копию в файл")
        shoot("Backup")
        tap("Вернуть из файла")
        shoot("Restore")
    }

    @Test
    fun copyFile() {
        val model = open(Route.Settings)
        val file = File.createTempFile("copy", ".json")
        val copy = CopyFile(model, screen.activity.contentResolver)
        val place = Uri.fromFile(file)
        assertTrue(runBlocking { copy.save(place) })
        val back = runBlocking { copy.read(place) }
        assertNotNull(back)
        assertEquals(
            model.data.value!!
                .items.size,
            back!!.records.count { it is com.stepwise.domain.model.Item },
        )
        file.writeText("не то")
        assertNull(runBlocking { copy.read(place) })
        assertNull(runBlocking { copy.read(Uri.fromFile(File("/нет/такого"))) })
    }

    @Test
    fun archive() {
        val model = open(Route.Archive, putAway)
        shoot("Archive")
        screen
            .onAllNodes(
                androidx.compose.ui.test
                    .hasText("Вернуть"),
            )[0]
            .performClick()
        screen.waitUntil {
            model.data.value!!
                .items.values
                .count { it.archivedOn != null } == 1
        }
    }

    @Test
    fun emptyArchive() {
        open(Route.Archive)
        shoot("ArchiveEmpty")
    }

    @Test
    fun search() {
        open(Route.Search)
        shoot("SearchStart")
        type("Поиск", "бо")
        shoot("Search")
        screen.onNodeWithContentDescription("Поиск").performTextReplacement("теннис")
        shoot("SearchNone")
        tap("Создать дело «теннис»")
        shoot("SearchCreate")
    }

    @Test
    fun howTo() {
        open(Route.HowTo)
        shoot("HowTo")
        tap("Как отмечать и двигать дела")
        tapIcon("Позвонить в банк: не сделано")
        tapIcon("Позвонить в банк: сделано")
        shoot("MarkHow")
    }

    @Test
    fun firstStart() {
        val model = open(records = listOf(Settings()))
        shoot("Welcome")
        tap("Начать")
        type("Дело", "Позвонить в банк")
        shoot("FirstTask")
        tap("Добавить")
        screen.waitUntil {
            model.data.value!!
                .items.size == 1
        }
        shoot("TodayFirst")
    }

    @Test
    fun darkPages() {
        open(records = Sample.all + Settings(theme = ThemeMode.DARK, welcomed = true))
        shoot("MainDark")
        tap("Цели")
        shoot("GoalsDark")
        tap("Все цели")
        tap("100 часов бокса")
        shoot("GoalHoursDark")
        tap("Вся история")
        shoot("HistoryDark")
    }
}
