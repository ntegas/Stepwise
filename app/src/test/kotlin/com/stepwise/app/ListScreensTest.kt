package com.stepwise.app

import com.stepwise.app.ui.Route
import org.junit.Assert.assertEquals
import org.junit.Test

/** Lists, the circle of "Зал" and the calendar. */
class ListScreensTest : Screens() {
    @Test
    fun lists() {
        open(Route.Lists)
        shoot("Lists")
        tap("Без даты")
        shoot("Undated")
    }

    @Test
    fun allDeeds() {
        open(Route.AllDeeds)
        shoot("AllTasks")
    }

    @Test
    fun plainList() {
        open(Route.ItemList("shop"))
        shoot("List")
        tapIcon("Ещё")
        shoot("ListMenu")
        tap("Показывать в «Сегодня»")
        tap("По частям")
        shoot("ListShow")
    }

    @Test
    fun pick() {
        open(Route.PickDeeds("shop"))
        tap("Хлеб")
        shoot("SelectTasks")
    }

    @Test
    fun words() {
        open(Route.ItemList("words"))
        shoot("ListWords")
    }

    @Test
    fun voice() {
        val model = open(Route.ItemList("voice"))
        shoot("ListVoice")
        tap("История")
        shoot("VoiceHistory")
        tap("Список")
        tap("Начать")
        screen.waitUntil {
            model.data.value
                ?.sessions
                ?.size == 9
        }
        shoot("TodayVoice")
    }

    @Test
    fun circle() {
        open(Route.Circle("hall"))
        shoot("ListDays")
        tap("Ближайшие")
        shoot("ListDaysNext")
        tap("История")
        shoot("GymHistory")
        tapIcon("Изменить")
        shoot("EditGym")
    }

    @Test
    fun circleDay() {
        open(Route.CircleDay("chest"))
        shoot("GymDay")
        tapIcon("Ещё")
        tap("Перенести")
        shoot("GymMove")
    }

    @Test
    fun newList() {
        val model = open(Route.Create(1))
        shoot("NewList")
        type("Название", "Поездка")
        type("Добавить дело", "Паспорт\n- Билеты\n\n3. Зарядка")
        shoot("NewListPaste")
        tap("Создать список")
        val trip = {
            model.data.value!!
                .items.values
                .firstOrNull { it.title == "Поездка" }
        }
        screen.waitUntil { trip() != null }
        val lines =
            model.data.value!!
                .children(trip()!!.id)
                .map { it.title }
        assertEquals(listOf("Паспорт", "Билеты", "Зарядка"), lines)
    }

    @Test
    fun calendar() {
        open(Route.Calendar)
        shoot("Calendar")
        tap("Неделя")
        shoot("CalWeek")
        tap("День")
        shoot("CalDay")
    }

    @Test
    fun past() {
        open(Route.Past("voice", "s:v6", "2026-12-22"))
        shoot("VoiceDay")
    }
}
