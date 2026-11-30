package com.stepwise.core.calculation

import com.stepwise.core.common.minusDays
import com.stepwise.core.common.plusDays
import com.stepwise.core.model.GoalProgressMode
import com.stepwise.core.model.LifecycleStatus
import kotlinx.datetime.LocalDate
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

private val TODAY = LocalDate(2026, 11, 30)

// A plain val + .copy() per test, not a 6-parameter builder function - PaceForecastInput is
// already a data class with exactly these 6 fields, so a wrapper function restating them all as
// defaults is both a duplicate of the constructor and, unlike the constructor/copy() itself,
// something detekt's LongParameterList rule actually flags.
private val DEFAULT_INPUT =
    PaceForecastInput(
        progressMode = GoalProgressMode.METRIC,
        status = LifecycleStatus.ACTIVE,
        targetValue = 100.0,
        currentValue = 72.0,
        deadline = TODAY.plusDays(98),
        createdOn = TODAY.minusDays(168),
    )

class PaceForecastCalculatorTest {
    @Test
    fun `reproduces PRODUCT_CANON §48's worked example - 100h target, 72h done, ahead of a required pace`() {
        // targetValue=100, currentValue=72 -> remaining=28 (matches §48's "Remaining 28h").
        // createdOn 168 days (24 weeks) ago -> currentPace = 72/24 = 3.0/week (matches §48 exactly).
        // deadline 98 days (14 weeks) away -> requiredPace = 28/14 = 2.0/week (§48's own ~2.1 is a
        // rounded illustration; 2.0 is the nearest clean number this test's day-count arithmetic
        // can hit exactly). currentPace(3.0) > requiredPace(2.0) -> Ahead, matching §48's own result.
        val result = paceForecast(DEFAULT_INPUT, TODAY)

        check(result is PaceForecastResult.OnTrack)
        assertEquals(28.0, result.remaining)
        assertEquals(2.0, result.requiredPacePerWeek)
        assertEquals(3.0, result.currentPacePerWeek)
        // weeksNeeded = 28/3 = 9.3333... weeks = 65.333... days -> ceil, not floor/round, is what
        // CALCULATION_ENGINE.md specifies - a mutation to floor/round would still pass every other
        // test in this file (the §49 test below lands on a whole number by construction), so this
        // non-integer case is the one place that distinction is actually load-bearing. Reproduces
        // the same figures pace_forecast_views_manual_check.sql's "Ahead goal" asserts in SQL.
        assertEquals(TODAY.plusDays(66), result.estimatedCompletion)
        assertEquals(32, result.daysAheadOfDeadline)
        assertEquals(PaceStatus.AHEAD, result.status)
        assertEquals(1.0, result.paceDeltaPerWeek)
    }

    @Test
    fun `reproduces PRODUCT_CANON §49's worked example - 14 days ahead of deadline`() {
        // targetValue=21, currentValue=7 -> remaining=14. 7 weeks of history at 7 total ->
        // currentPace=1.0/week -> weeksNeeded=14 weeks=98 days exactly. deadline is 112 days away
        // (98 + 14) -> estimated completion lands 14 days before it.
        val result =
            paceForecast(
                DEFAULT_INPUT.copy(
                    targetValue = 21.0,
                    currentValue = 7.0,
                    createdOn = TODAY.minusDays(49),
                    deadline = TODAY.plusDays(112),
                ),
                TODAY,
            )

        check(result is PaceForecastResult.OnTrack)
        assertEquals(TODAY.plusDays(98), result.estimatedCompletion)
        assertEquals(14, result.daysAheadOfDeadline)
    }

    @Test
    fun `behind a required pace is reported as BEHIND with a negative delta`() {
        // remaining=50 (10-week deadline -> requiredPace=5.0/week), currentPace=2.5/week (20
        // weeks of history at 50 total) -> behind by 2.5/week.
        val result =
            paceForecast(
                DEFAULT_INPUT.copy(
                    currentValue = 50.0,
                    createdOn = TODAY.minusDays(140),
                    deadline = TODAY.plusDays(70),
                ),
                TODAY,
            )

        check(result is PaceForecastResult.OnTrack)
        assertEquals(5.0, result.requiredPacePerWeek)
        assertEquals(2.5, result.currentPacePerWeek)
        assertEquals(PaceStatus.BEHIND, result.status)
        assertEquals(-2.5, result.paceDeltaPerWeek, 0.0001)
    }

    @Test
    fun `AlreadyReached when currentValue has met or passed targetValue`() {
        val result = paceForecast(DEFAULT_INPUT.copy(currentValue = 100.0), TODAY)

        assertTrue(result is PaceForecastResult.AlreadyReached)
    }

    @Test
    fun `AlreadyReached when currentValue has overshot targetValue`() {
        val result = paceForecast(DEFAULT_INPUT.copy(currentValue = 140.0), TODAY)

        assertTrue(result is PaceForecastResult.AlreadyReached)
    }

    @Test
    fun `NoHistoryYet when zero progress has been logged - no false precision from a 0 over elapsed-time pace`() {
        val result = paceForecast(DEFAULT_INPUT.copy(currentValue = 0.0), TODAY)

        assertEquals(PaceForecastResult.NoHistoryYet, result)
    }

    @Test
    fun `NoHistoryYet when the Goal was created today - no elapsed time to derive a pace from`() {
        val result = paceForecast(DEFAULT_INPUT.copy(createdOn = TODAY), TODAY)

        assertEquals(PaceForecastResult.NoHistoryYet, result)
    }

    @Test
    fun `NoHistoryYet when currentValue is null (TARGET_VALUE mode with no reading yet)`() {
        val result =
            paceForecast(
                DEFAULT_INPUT.copy(progressMode = GoalProgressMode.TARGET_VALUE, currentValue = null),
                TODAY,
            )

        assertEquals(PaceForecastResult.NoHistoryYet, result)
    }

    @Test
    fun `DeadlinePassed when the deadline is today, with remaining and a computable pace carried for context`() {
        val result = paceForecast(DEFAULT_INPUT.copy(deadline = TODAY), TODAY)

        check(result is PaceForecastResult.DeadlinePassed)
        assertEquals(28.0, result.remaining)
        assertEquals(3.0, result.currentPacePerWeek)
    }

    @Test
    fun `DeadlinePassed when the deadline is in the past`() {
        val result = paceForecast(DEFAULT_INPUT.copy(deadline = TODAY.minusDays(10)), TODAY)

        assertTrue(result is PaceForecastResult.DeadlinePassed)
    }

    @Test
    fun `DeadlinePassed takes precedence over NoHistoryYet - an overdue Goal with no history is still overdue first`() {
        val result = paceForecast(DEFAULT_INPUT.copy(deadline = TODAY.minusDays(10), currentValue = 0.0), TODAY)

        check(result is PaceForecastResult.DeadlinePassed)
        assertEquals(null, result.currentPacePerWeek)
    }

    @Test
    fun `AlreadyReached takes precedence over DeadlinePassed - a completed overdue Goal is reported as reached`() {
        val result = paceForecast(DEFAULT_INPUT.copy(deadline = TODAY.minusDays(10), currentValue = 100.0), TODAY)

        assertTrue(result is PaceForecastResult.AlreadyReached)
    }

    @Test
    fun `NotApplicable for FREQUENCY mode - inherently period-scoped, no single distance to a target`() {
        val result = paceForecast(DEFAULT_INPUT.copy(progressMode = GoalProgressMode.FREQUENCY), TODAY)

        assertEquals(PaceForecastResult.NotApplicable, result)
    }

    @Test
    fun `NotApplicable for MILESTONES mode - a completion percentage, not a physical unit remaining`() {
        val result = paceForecast(DEFAULT_INPUT.copy(progressMode = GoalProgressMode.MILESTONES), TODAY)

        assertEquals(PaceForecastResult.NotApplicable, result)
    }

    @Test
    fun `NotApplicable for TASKS mode`() {
        val result = paceForecast(DEFAULT_INPUT.copy(progressMode = GoalProgressMode.TASKS), TODAY)

        assertEquals(PaceForecastResult.NotApplicable, result)
    }

    @Test
    fun `NotApplicable for MANUAL mode - no stored value to pace at all`() {
        val result = paceForecast(DEFAULT_INPUT.copy(progressMode = GoalProgressMode.MANUAL), TODAY)

        assertEquals(PaceForecastResult.NotApplicable, result)
    }

    @Test
    fun `NotApplicable when targetValue is null`() {
        val result = paceForecast(DEFAULT_INPUT.copy(targetValue = null), TODAY)

        assertEquals(PaceForecastResult.NotApplicable, result)
    }

    @Test
    fun `NotApplicable when deadline is null`() {
        val result = paceForecast(DEFAULT_INPUT.copy(deadline = null), TODAY)

        assertEquals(PaceForecastResult.NotApplicable, result)
    }

    @Test
    fun `NotApplicable when the Goal is PAUSED`() {
        val result = paceForecast(DEFAULT_INPUT.copy(status = LifecycleStatus.PAUSED), TODAY)

        assertEquals(PaceForecastResult.NotApplicable, result)
    }

    @Test
    fun `NotApplicable when the Goal is COMPLETED`() {
        val result = paceForecast(DEFAULT_INPUT.copy(status = LifecycleStatus.COMPLETED), TODAY)

        assertEquals(PaceForecastResult.NotApplicable, result)
    }

    @Test
    fun `NotApplicable when the Goal is ARCHIVED`() {
        val result = paceForecast(DEFAULT_INPUT.copy(status = LifecycleStatus.ARCHIVED), TODAY)

        assertEquals(PaceForecastResult.NotApplicable, result)
    }
}
