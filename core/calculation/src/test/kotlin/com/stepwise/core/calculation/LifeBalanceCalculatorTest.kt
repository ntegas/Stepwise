package com.stepwise.core.calculation

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class LifeBalanceCalculatorTest {
    @Test
    fun `attentionMinutes sums every qualifying duration reading`() {
        val result =
            lifeAreaAttention(listOf(30.0, 45.0), currentSessionCount = 2, previousDurationMinutes = emptyList())

        assertEquals(75.0, result.attentionMinutes)
    }

    @Test
    fun `no duration-tracked session this period is null, not zero`() {
        val result = lifeAreaAttention(emptyList(), currentSessionCount = 3, previousDurationMinutes = emptyList())

        assertNull(result.attentionMinutes)
        assertEquals(3, result.sessionCount)
    }

    @Test
    fun `trend is a positive percent when attention grew`() {
        val result =
            lifeAreaAttention(
                currentDurationMinutes = listOf(120.0),
                currentSessionCount = 1,
                previousDurationMinutes = listOf(100.0),
            )

        assertEquals(20.0, result.attentionTrendPercent)
    }

    @Test
    fun `trend is null when the previous period has no attention data to compare against`() {
        val result =
            lifeAreaAttention(
                currentDurationMinutes = listOf(60.0),
                currentSessionCount = 1,
                previousDurationMinutes = emptyList(),
            )

        assertNull(result.attentionTrendPercent)
    }

    @Test
    fun `trend is null rather than a division by zero when previous attention was exactly zero`() {
        val result =
            lifeAreaAttention(
                currentDurationMinutes = listOf(60.0),
                currentSessionCount = 1,
                previousDurationMinutes = listOf(0.0),
            )

        assertNull(result.attentionTrendPercent)
    }
}
