package com.stepwise.feature.tasksinbox

import com.stepwise.core.model.TaskId
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class ActionPhraseTest {
    private val today = LocalDate(2026, 12, 31)

    @Test
    fun `dates follow the local calendar and accept explicit valid clock times`() {
        val draft = TaskFormUiState(title = "  Read book  TOMORROW at 9:05 ")
        assertEquals(ActionPhrase(today, "Read book", LocalDate(2027, 1, 1), "09:05"), draft.suggestPhrase(today))
        assertEquals(today, draft.copy(title = "Почта сегодня").suggestPhrase(today)?.date)
        assertEquals(LocalDate(2027, 1, 2), draft.copy(title = "Кино послезавтра 20:30").suggestPhrase(today)?.date)
    }

    @Test
    fun `invalid ambiguous and unsupported suffixes stay literal`() {
        for (text in listOf(
            "today",
            "Run today tomorrow",
            "Box tomorrow at",
            "Run сегодня 24:10",
            "Read tomorrow 09:60",
            "Call 10:00 tomorrow",
            "Call 10:00, tomorrow at 11:00",
            "Run today, tomorrow at 12:00",
            "Читать завтра в 19:00 на час",
            "todayish",
        )) {
            assertNull(TaskFormUiState(title = text).suggestPhrase(today), text)
        }
    }

    @Test
    fun `existing schedule and edit mode take precedence`() {
        val draft = TaskFormUiState(title = "Row today")
        assertNull(draft.copy(time = "12:00").suggestPhrase(today))
        assertNull(draft.copy(reminderMinutesBefore = 10).suggestPhrase(today))
        assertNull(draft.copy(mode = TaskFormMode.Edit(TaskId("task"))).suggestPhrase(today))
        assertNull(draft.copy(repeatDays = setOf(DayOfWeek.MONDAY)).suggestPhrase(today))
    }
}
