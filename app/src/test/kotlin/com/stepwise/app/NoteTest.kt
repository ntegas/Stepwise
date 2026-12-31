package com.stepwise.app

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import com.stepwise.app.ui.Route
import com.stepwise.domain.model.Item
import com.stepwise.domain.model.Schedule
import org.junit.Test

/** A note is written where the deed or the exercise is read, and its short first line stays under the name. */
class NoteTest : Screens() {
    private val gym = Item("gym", "Тренировка", Sample.today, schedule = Schedule(Sample.today))

    @Test
    fun emptyNoteHasItsRow() {
        val model = open(Route.Deed("gym"), listOf(gym))
        screen.onNodeWithText("Заметка").performScrollTo().performClick()
        screen.onNodeWithContentDescription("Заметка").performTextInput("Взять пояс")
        screen.waitUntil {
            model.data.value!!
                .items
                .getValue("gym")
                .note == "Взять пояс"
        }
    }

    @Test
    fun setsStayUnderTheName() {
        val press =
            Item("press", "Жим", Sample.today, parentId = "gym", note = "3×10\nЛокти ближе к корпусу, не спешить")
        open(Route.Deed("gym"), listOf(gym, press))
        screen.onNode(hasText("3×10")).assertIsDisplayed()
        screen.onNodeWithText("Локти ближе", substring = true).assertDoesNotExist()
        screen.onNodeWithContentDescription("Заметка: Жим").performScrollTo().performClick()
        screen.onNodeWithText("Локти ближе к корпусу, не спешить").assertIsDisplayed()
        shoot("StepNote")
    }
}
