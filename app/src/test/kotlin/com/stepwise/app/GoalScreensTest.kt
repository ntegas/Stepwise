package com.stepwise.app

import com.stepwise.app.ui.Route
import org.junit.Test

/** Goals, spheres and the page of every kind of goal. */
class GoalScreensTest : Screens() {
    @Test
    fun goals() {
        open(Route.Goals)
        shoot("Goals")
        tap("Все цели")
        shoot("GoalsAll")
        tap("Достигнутые: 2")
        shoot("GoalsDone")
        tap("50 часов бокса")
        shoot("GoalReached")
    }

    @Test
    fun noGoals() {
        open(Route.Goals, records = emptyList())
        tap("Все цели")
        shoot("GoalsEmpty")
    }

    @Test
    fun area() {
        open(Route.AreaPage("HEALTH"))
        shoot("Area")
    }

    @Test
    fun emptyArea() {
        open(Route.AreaPage("FAMILY"))
        shoot("AreaEmpty")
    }

    @Test
    fun hours() {
        open(Route.GoalPage("box100"))
        shoot("GoalHours")
        tapIcon("Ещё")
        shoot("GoalHoursMenu")
        tap("Поставить на паузу")
        screen.waitForIdle()
        shoot("GoalPaused")
    }

    @Test
    fun lessons() {
        open(Route.GoalPage("eng120"))
        shoot("GoalCount")
    }

    @Test
    fun kilometres() {
        val model = open(Route.GoalPage("run300"))
        shoot("GoalNumber")
        type("Прибавить, км", "12,5")
        tap("Записать")
        screen.waitUntil {
            model.data.value!!
                .goalEntries
                .size == 10
        }
        tap("Привязать готовые дела")
        shoot("LinkTasks")
    }

    @Test
    fun wordsFromList() {
        open(Route.GoalPage("vocabulary"))
        shoot("GoalWords")
    }

    @Test
    fun money() {
        open(Route.GoalPage("save"))
        shoot("GoalMoney")
    }

    @Test
    fun stages() {
        open(Route.GoalPage("job"))
        shoot("GoalStages")
    }

    @Test
    fun plain() {
        open(Route.GoalPage("health"))
        shoot("GoalYesNo")
    }

    @Test
    fun noDeeds() {
        open(Route.GoalPage("guitar"))
        shoot("GoalNoTasks")
    }
}
