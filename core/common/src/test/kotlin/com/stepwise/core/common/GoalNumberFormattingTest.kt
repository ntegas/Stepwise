package com.stepwise.core.common

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import java.util.Locale

class GoalNumberFormattingTest {
    @Test
    fun `small targets and weekly rates stay visible with the selected decimal separator`() {
        assertEquals("0.0004", formatGoalNumber(0.0004, Locale.US))
        assertEquals("0,0004", formatGoalNumber(0.0004, Locale.forLanguageTag("ru"), rate = true))
        assertEquals("3.33", formatGoalNumber(10.0 / 3.0, Locale.US, rate = true))
        assertEquals("10", formatGoalNumber(10.0, Locale.US))
    }
}
