package com.stepwise.app

import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.performClick
import com.stepwise.app.ui.Route
import kotlinx.coroutines.runBlocking
import org.junit.Test

/** "Сегодня", creating a deed, its page and running timers. */
class ScreensTest : Screens() {
    @Test
    fun today() {
        open()
        shoot("Main")
        tapIcon("Ещё: Отчёт для работы")
        shoot("Actions")
        screen.onAllNodesWithText("Перенести").onLast().performClick()
        shoot("Move")
    }

    @Test
    fun runningTimers() {
        val model = open()
        // The lower one first: the strip of a running timer comes up from below and would take the tap.
        tapIcon("Запустить таймер: Планка")
        tapIcon("Запустить таймер: Бокс")
        screen.waitUntil {
            model.data.value
                ?.runs
                ?.size == 2
        }
        now += kotlin.time.Duration.parse("26s")
        runBlocking { model.beat() }
        shoot("TodayTimer")
        tap("Планка 0:14 · Бокс 0:26")
        shoot("RunOpen")
    }

    @Test
    fun create() {
        open(Route.Create())
        shoot("NewTask")
        tap("Время")
        tap("С … до …")
        shoot("TimeSheet")
        tap("Время")
        tap("Повтор")
        tap("По дням недели")
        shoot("RepeatSheet")
        tap("По датам")
        shoot("RepeatDates")
        tap("Повтор")
        tap("Помогает цели")
        tap("Пробежать 300 км")
        shoot("GoalLinkNum")
    }

    @Test
    fun deeds() {
        open(Route.Deed("box"))
        shoot("Task")
    }

    @Test
    fun editing() {
        open(Route.Edit("box"))
        shoot("EditTask")
        tap("Работа на мешке")
        shoot("StepEdit")
    }

    @Test
    fun morning() {
        open(Route.Deed("morning"))
        shoot("TaskSteps")
    }

    @Test
    fun plank() {
        open(Route.Deed("plank"))
        shoot("TaskPlank")
    }

    @Test
    fun simple() {
        open(Route.Deed("gift"))
        shoot("TaskPlain")
    }

    @Test
    fun report() {
        open(Route.Deed("report"))
        shoot("TaskReport")
    }

    @Test
    fun nothingYet() {
        open(records = listOf(Sample.goals.first()))
        shoot("TodayEmpty")
    }
}
