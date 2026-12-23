package com.stepwise.app.routine

import kotlinx.datetime.LocalDate
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class RoutineCycleDatesTest {
    @Test
    fun `cycle ends on or after the configured start`() {
        val today = LocalDate(2026, 12, 18)
        val dates = RoutineCycleDates("2026-12-19", "2027-01-29", startEdited = true, endEdited = true)
        assertFalse(dates.invalid(today))
        assertTrue(dates.copy(endText = "2026-12-18").invalid(today))
        assertTrue(dates.copy(endText = "incorrect").invalid(today))
    }
}
