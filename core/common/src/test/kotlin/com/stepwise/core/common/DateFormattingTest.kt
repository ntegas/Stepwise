package com.stepwise.core.common

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import kotlin.time.Duration
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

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

    @Test
    fun `formatElapsedTimer matches PRODUCT_CANON's own Timer display shape`() {
        // PRODUCT_CANON.md §34's own worked example.
        assertEquals("01:17:32", formatElapsedTimer(1.hours + 17.minutes + 32.seconds))
    }

    @Test
    fun `formatElapsedTimer zero-pads every component under ten`() {
        assertEquals("00:05:09", formatElapsedTimer(5.minutes + 9.seconds))
    }

    @Test
    fun `formatElapsedTimer shows zero elapsed as 00_00_00`() {
        assertEquals("00:00:00", formatElapsedTimer(Duration.ZERO))
    }
}
