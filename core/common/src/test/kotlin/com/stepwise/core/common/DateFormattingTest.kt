package com.stepwise.core.common

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class DateFormattingTest {
    @Test
    fun `formatDurationMinutes shows minutes alone under an hour`() {
        assertEquals("30m", formatDurationMinutes(30))
    }

    @Test
    fun `formatDurationMinutes shows hours alone on an exact hour`() {
        assertEquals("32h", formatDurationMinutes(32 * 60))
    }

    @Test
    fun `formatDurationMinutes combines hours and minutes, zero-padded`() {
        assertEquals("1h05m", formatDurationMinutes(65))
    }

    @Test
    fun `formatDurationMinutes combines hours and double-digit minutes`() {
        assertEquals("3h20m", formatDurationMinutes(200))
    }

    @Test
    fun `formatDurationMinutes shows zero minutes as 0m, not 0h`() {
        assertEquals("0m", formatDurationMinutes(0))
    }
}
