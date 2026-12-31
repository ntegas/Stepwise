package com.stepwise.app

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import com.stepwise.app.ui.Route
import com.stepwise.domain.model.Repeat
import org.junit.Assert.assertEquals
import org.junit.Test
import org.robolectric.annotation.Config

/** A person makes a training circle with nothing but the app, on a narrow phone and with long names. */
@Config(sdk = [35], qualifiers = "ru-w360dp-h780dp-xhdpi", application = android.app.Application::class)
class RoutineTest : Screens() {
    private val chest = "День 1. Грудь и трицепс, тяжёлые подходы"
    private val back = "День 2. Спина и бицепс, тяга и подтягивания"

    private fun press(text: String) {
        await(text)
        val node = screen.onNodeWithText(text)
        // The buttons at the foot and the tabs don't scroll.
        runCatching { node.performScrollTo() }
        node.performClick()
        screen.waitForIdle()
    }

    private fun step(name: String) {
        press("Добавить шаг")
        type("Название", name)
        press("Готово")
    }

    @Test
    fun madeByHand() {
        val model = open(Route.Create(), emptyList())
        type("Название", "Зал")
        shoot("Routine1")
        step(chest)
        step(back)
        press("Повтор")
        press("По кругу")
        shoot("Routine2")
        screen.onNodeWithText("Добавить").performClick()
        screen.waitUntil(3000) {
            model.data.value!!
                .items.size == 3
        }
        val hall =
            model.data.value!!
                .items.values
                .single { it.parentId == null }
        assertEquals(Repeat.Circle(2), hall.schedule.repeat)
    }

    @Test
    fun longNamesInComing() {
        open(Route.Create(), emptyList())
        type("Название", "Зал")
        step(chest)
        step(back)
        press("Повтор")
        press("По кругу")
        screen.onNodeWithText("Добавить").performClick()
        press("Списки")
        press("Зал")
        shoot("Routine3")
        press("Ближайшие")
        shoot("Routine4")
        press("Дни")
        press(back)
        press("Добавить упражнение")
        type("Название", "Тяга")
        press("Готово")
        shoot("Routine5")
        screen.onNodeWithText("Тяга").assertIsDisplayed()
    }

    /** The owner renamed days of a circle whose first day was done. */
    @Test
    fun marksOutliveRenaming() {
        val model = open(Route.Create(), emptyList())
        type("Название", "Зал")
        step(chest)
        step(back)
        press("Повтор")
        press("По кругу")
        screen.onNodeWithText("Добавить").performClick()
        press("Списки")
        press("Зал")
        press(chest)
        press("Добавить упражнение")
        type("Название", "Жим")
        press("Готово")
        press("Сегодня")
        screen.onNodeWithContentDescription("$chest: не сделано").performClick()
        screen.waitUntil(3000) {
            model.data.value!!
                .marks
                .isNotEmpty()
        }
        val before = model.data.value!!.marks
        listOf(chest to "Грудь", back to "Спина").forEach { (old, new) ->
            press("Списки")
            press("Зал")
            tapIcon("Изменить")
            press(old)
            screen.onNodeWithContentDescription("Название").performTextReplacement(new)
            press("Готово")
            press("Сохранить")
        }
        press("Сегодня")
        screen.waitForIdle()
        screen.onNodeWithContentDescription("Грудь: сделано").assertExists()
        assertEquals(before, model.data.value!!.marks)
    }
}
