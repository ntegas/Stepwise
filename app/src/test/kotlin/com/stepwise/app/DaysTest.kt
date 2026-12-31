package com.stepwise.app

import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeRight
import org.junit.Test

/** The main page goes on to the coming days and back. */
class DaysTest : Screens() {
    @Test
    fun arrowsGoToTheNextDaysAndBack() {
        open()
        screen.onNodeWithContentDescription("Предыдущий день").assertDoesNotExist()
        tapIcon("Следующий день")
        screen.onNodeWithText("Четверг, 31 декабря").assertExists()
        shoot("TodayTomorrow")
        tapIcon("Следующий день")
        screen.onNodeWithText("1 января").assertExists()
        shoot("TodayLater")
        tapIcon("Предыдущий день")
        tapIcon("Предыдущий день")
        screen.onNodeWithText("Среда, 30 декабря").assertExists()
    }

    @Test
    fun swipeTurnsTheDay() {
        open()
        screen.onRoot().performTouchInput { swipeLeft() }
        screen.onNodeWithText("Четверг, 31 декабря").assertExists()
        screen.onRoot().performTouchInput { swipeRight() }
        screen.onRoot().performTouchInput { swipeRight() }
        screen.onNodeWithText("Среда, 30 декабря").assertExists()
    }

    @Test
    fun plusCreatesOnTheShownDayAndTheTabReturnsToToday() {
        open()
        tapIcon("Следующий день")
        tapIcon("Создать")
        screen.onNodeWithText("завтра").assertExists()
        screen.onAllNodesWithText("Сегодня")[0].let { tap("Сегодня") }
        screen.onNodeWithText("Среда, 30 декабря").assertExists()
    }
}
