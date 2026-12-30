package com.stepwise.domain

import com.stepwise.domain.engine.Search
import com.stepwise.domain.model.Goal
import com.stepwise.domain.model.Item
import com.stepwise.domain.model.ItemKind
import com.stepwise.domain.model.ListShow
import com.stepwise.domain.model.Repeat
import com.stepwise.domain.model.Schedule
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class SearchTest {
    private val world = World()

    private fun deeds(question: String) = Search(world.data).find(question).deeds.map { it.title }

    @Test
    fun `the start of a name goes before the start of a word and the middle`() {
        listOf("Забор", "Бинты для бокса", "Бокс", "Уборка").forEach { world.deed(it) }
        assertEquals(listOf("Бокс", "Бинты для бокса", "Забор", "Уборка").sorted(), deeds("бо").sorted())
        assertEquals(listOf("Бокс", "Бинты для бокса"), deeds("бо").take(2))
    }

    @Test
    fun `case and the letter ё do not matter`() {
        world.deed("Всё убрать")
        assertEquals(listOf("Всё убрать"), deeds("ВСЕ"))
        assertEquals(0..2, Search.place("Всё убрать", "все"))
    }

    @Test
    fun `an empty question shows everything but the words of a long list`() {
        val list = Item("l", "Слова", world.today, ItemKind.LIST, show = ListShow.Parts(10))
        world.put(list, Goal("g", "Цель", world.today))
        world.deed("cat", parent = list)
        world.deed("Бокс")
        val gym = world.deed("Зал", Schedule(world.today, repeat = Repeat.Circle(1)))
        world.deed("Грудь", parent = gym)
        val found = Search(world.data).find("  ")
        assertEquals(setOf("Бокс", "Грудь"), found.deeds.map { it.title }.toSet())
        assertEquals(setOf("Слова", "Зал"), found.lists.map { it.title }.toSet())
        assertEquals(listOf("Цель"), found.goals.map { it.title })
        assertEquals(listOf("cat"), deeds("ca"))
    }

    @Test
    fun `what is put away or deleted is not found`() {
        val deed = world.deed("Утро")
        world.deed("Умыться", parent = deed)
        world.apply(world.editing.archive(deed))
        assertTrue(Search(world.data).find("у").isEmpty)
        assertNull(Search.place("Утро", "вечер"))
    }
}
