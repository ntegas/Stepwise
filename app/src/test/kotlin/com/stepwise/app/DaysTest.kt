package com.stepwise.app

import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeRight
import com.stepwise.app.ui.Route
import com.stepwise.domain.engine.Planner
import com.stepwise.domain.engine.plusDays
import org.junit.Test

/** The main page turns to the days before and after today. */
class DaysTest : Screens() {
    @Test
    fun arrowsGoToTheNextDaysAndBack() {
        open()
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
        screen.onNodeWithText("Среда, 30 декабря").assertExists()
        screen.onRoot().performTouchInput { swipeRight() }
        screen.onNodeWithText("Вчера").assertExists()
    }

    @Test
    fun pastDayShowsWhatWasDoneAndWhatWasNot() {
        val model = open()
        repeat(2) { tapIcon("Предыдущий день") }
        screen.onNodeWithText("28 декабря").assertExists()
        shoot("TodayPast")
        val day = model.today.plusDays(-2)
        val open =
            model.data.value!!
                .let { Planner(it, model.today).plan(day).lines }
                .first { it.state == null }
        tapIcon("${open.item.title}: не сделано")
        screen.waitUntil(3000) {
            model.data.value!!
                .mark(open.item.id, open.key)
                ?.day == day
        }
        tap("Сегодня")
        screen.onNodeWithText("Среда, 30 декабря").assertExists()
    }

    @Test
    fun dayOfStatisticsOpensThatDay() {
        open(Route.Statistics)
        screen.onNode(hasContentDescription("28 декабря", substring = true)).performClick()
        screen.onNodeWithText("Понедельник").assertExists()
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
