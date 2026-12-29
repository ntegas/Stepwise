package com.stepwise.feature.tasksinbox

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class ListCopyTextTest {
    @Test
    fun `joins the title and every item on its own line, with no status or date`() {
        val text = buildListCopyText("Покупки", listOf("Молоко", "Хлеб", "Сыр"))
        assertEquals("Покупки\nМолоко\nХлеб\nСыр", text)
    }

    @Test
    fun `an empty list copies the title alone, with no trailing newline`() {
        assertEquals("Покупки", buildListCopyText("Покупки", emptyList()))
    }

    @Test
    fun `preserves the given item order rather than sorting it`() {
        val text = buildListCopyText("Список", listOf("Сыр", "Молоко"))
        assertEquals("Список\nСыр\nМолоко", text)
    }

    @Test
    fun `a title containing an embedded newline still joins one line per argument`() {
        // Titles are validated non-blank, not newline-free, so this pins current behavior
        // rather than assuming it can't happen - the join itself has no awareness of titles.
        val text = buildListCopyText("Утро\nвечер", listOf("Зарядка"))
        assertEquals("Утро\nвечер\nЗарядка", text)
    }
}
