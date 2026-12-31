package com.stepwise.app

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.stepwise.app.ui.Route
import kotlinx.coroutines.runBlocking
import kotlinx.datetime.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Test
import kotlin.time.Duration.Companion.days

/** What was begun in "Создать" waits until it is saved or begun anew. */
class UnfinishedTest : Screens() {
    private fun begin() = tapIcon("Создать")

    private fun name() = screen.onNodeWithContentDescription("Название")

    @Test
    fun deed() {
        val model = open(Route.Today)
        begin()
        type("Название", "Бокс")
        screen.onNodeWithText("Добавить шаг").performScrollTo().performClick()
        type("Название", "Разминка")
        tap("Готово")
        tapIcon("Назад")
        now += 2.days
        runBlocking { model.beat() }
        begin()
        screen.onNodeWithText("Вы начали это раньше.").assertIsDisplayed()
        name().assertTextContains("Бокс")
        shoot("Unfinished")
        tap("Добавить")
        screen.waitUntil {
            model.data.value!!
                .items.values
                .any { it.title == "Разминка" && it.createdOn == LocalDate(2027, 1, 1) }
        }
        val saved =
            model.data.value!!
                .items.values
                .single { it.title == "Бокс" && it.id != "box" }
        assertEquals(LocalDate(2027, 1, 1), saved.schedule.date)
        begin()
        screen.onNodeWithText("Вы начали это раньше.").assertDoesNotExist()
    }

    @Test
    fun anew() {
        open(Route.Today)
        begin()
        tapIcon("Назад")
        begin()
        screen.onNodeWithText("Вы начали это раньше.").assertDoesNotExist()
        type("Название", "Бокс")
        tapIcon("Назад")
        begin()
        tap("Начать заново")
        screen.onNodeWithText("Бокс").assertDoesNotExist()
        tapIcon("Назад")
        begin()
        screen.onNodeWithText("Вы начали это раньше.").assertDoesNotExist()
    }

    @Test
    fun listAndGoal() {
        open(Route.Today)
        begin()
        tap("Новый список")
        type("Название", "Поездка")
        type("Добавить дело", "Паспорт\nБилеты\n")
        tap("Новая цель")
        type("Чего хотите достичь", "Накопить")
        tapIcon("Назад")
        begin()
        tap("Новый список")
        name().assertTextContains("Поездка")
        screen.onNodeWithText("Билеты").assertIsDisplayed()
        tap("Новая цель")
        screen.onNodeWithText("Накопить").assertIsDisplayed()
    }
}
