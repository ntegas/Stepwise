package com.stepwise.app

import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performTextReplacement
import com.stepwise.app.ui.Route
import com.stepwise.domain.model.Goal
import com.stepwise.domain.model.Metric
import org.junit.Assert.assertEquals
import org.junit.Test

/** Creating a goal: alone, from a deed, with stages. */
class GoalFormTest : Screens() {
    @Test
    fun newGoal() {
        val model = open(Route.Create(2))
        shoot("NewGoal")
        type("Чего хотите достичь", "Прочитать 20 книг")
        tap("Количество")
        shoot("NewGoalNumber")
        screen.onNodeWithContentDescription("Сколько").performTextReplacement("20")
        screen.onNodeWithContentDescription("В чём").performTextReplacement("книг")
        tap("Сфера жизни")
        shoot("AreaPick")
        tap("Образование")
        tap("Создать цель")
        val made = {
            model.data.value!!
                .goals.values
                .firstOrNull { it.title == "Прочитать 20 книг" }
        }
        screen.waitUntil { made() != null }
        val goal: Goal = made()!!
        assertEquals(Triple(Metric.AMOUNT, 20.0, "книг"), Triple(goal.metric, goal.target, goal.unit))
        shoot("NewGoalPage")
    }

    @Test
    fun newStages() {
        val model = open(Route.Create(2))
        type("Чего хотите достичь", "Получить права")
        tap("Этапы")
        type("Добавить этап", "Теория\nПрактика")
        shoot("NewGoalStages")
        tap("Создать цель")
        screen.waitUntil {
            model.data.value!!
                .items.values
                .count { it.title == "Теория" || it.title == "Практика" } == 2
        }
    }

    @Test
    fun goalFromDeed() {
        val model = open(Route.Create())
        type("Название", "Гитара")
        tap("Помогает цели")
        tap("Создать новую цель")
        shoot("NewGoalLink")
        type("Чего хотите достичь", "Сыграть концерт")
        tap("Создать и связать")
        shoot("NewTaskGoal")
        tap("Добавить")
        val deed = {
            model.data.value!!
                .items.values
                .firstOrNull { it.title == "Гитара" }
        }
        screen.waitUntil { deed() != null }
        assertEquals(
            "Сыграть концерт",
            model.data.value!!
                .goals[deed()!!.goalId]
                ?.title,
        )
    }

    @Test
    fun editGoal() {
        open(Route.EditGoal("run300"))
        shoot("EditGoal")
    }

    @Test
    fun dateOfStage() {
        val model = open(Route.Create(goalId = "job", day = Route.NO_DAY))
        type("Название", "Выбрать дату выхода")
        tap("Добавить")
        val stage = {
            model.data.value!!
                .items.values
                .firstOrNull { it.title == "Выбрать дату выхода" }
        }
        screen.waitUntil { stage() != null }
        assertEquals(null, stage()!!.schedule.date)
        assertEquals("job", stage()!!.goalId)
    }
}
