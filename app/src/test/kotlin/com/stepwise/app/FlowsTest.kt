package com.stepwise.app

import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import com.stepwise.app.ui.Route
import org.junit.Assert.assertEquals
import org.junit.Test

/** What a person does step by step, where the review of 30 December 2026 found mistakes. */
class FlowsTest : Screens() {
    private fun wait(until: () -> Boolean) = screen.waitUntil(3000) { until() }

    private fun AppModel.item(id: String) = data.value!!.items.getValue(id)

    @Test
    fun repeatAddedLater() {
        val model = open(Route.Deed("report", "report", "once", "report|once", "2026-12-30"))
        tapIcon("Изменить")
        tap("Повтор")
        tap("Каждый день")
        tap("Сохранить")
        wait { model.item("report").schedule.repeat != null }
        tap("Сделано")
        wait {
            model.data.value!!
                .marksOf("report")
                .isNotEmpty()
        }
        assertEquals(
            "2026-12-30",
            model.data.value!!
                .marksOf("report")
                .single()
                .key,
        )
    }

    @Test
    fun dayAddedToCircle() {
        val model = open(Route.Circle("hall"))
        tap("Добавить день")
        type("Название", "Руки")
        tap("Готово")
        wait {
            model.data.value!!
                .children("hall")
                .size == 5
        }
        screen.onNodeWithText("Руки").assertExists()
        screen.onNodeWithText("Ближайшие").assertExists()
    }

    @Test
    fun bothSidesOfCreateKeepTheirText() {
        open(Route.Create())
        type("Название", "Позвонить")
        tap("Новый список")
        type("Название", "Поездка")
        tap("Новое дело")
        screen.onNodeWithText("Позвонить").assertExists()
        tap("Новый список")
        screen.onNodeWithText("Поездка").assertExists()
    }

    @Test
    fun deletedFromTheForm() {
        val model = open(Route.Lists)
        tap("Без даты")
        tapIcon("Ещё: Хлеб")
        tap("Изменить")
        screen.onNodeWithText("Удалить дело").performScrollTo().performClick()
        wait { "bread" !in model.data.value!!.items }
        screen.onNodeWithText("Починить кран").assertExists()
        tap("Вернуть")
        wait { "bread" in model.data.value!!.items }
    }

    @Test
    fun wrongMarkOfUndatedDeed() {
        val model = open(Route.Undated)
        screen.onNodeWithContentDescription("Хлеб: ", substring = true).performClick()
        wait { model.data.value!!.mark("bread", "once") != null }
        screen.onNodeWithText("Хлеб").assertExists()
    }

    @Test
    fun listRenamedByTyping() {
        val model = open(Route.ItemList("shop"))
        tapIcon("Ещё")
        screen.onNodeWithContentDescription("Название списка").performTextReplacement("Продукты")
        wait { model.item("shop").title == "Продукты" }
    }
}
