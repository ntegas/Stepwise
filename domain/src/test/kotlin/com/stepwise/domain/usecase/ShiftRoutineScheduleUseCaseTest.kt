package com.stepwise.domain.usecase

import com.stepwise.core.common.AppResult
import com.stepwise.core.model.CompositionPlacement
import com.stepwise.core.model.ExecutableKind
import com.stepwise.core.model.RecurrencePattern
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/**
 * FB-W08/W09 logic review (HIGH): [shiftRoutinePlacements]'s own no-op guard used to reject a real
 * shift for any single, *bounded* daily/EveryNDays(1) placement - trivially "all remaining
 * placements look alike" is true for one element regardless of its own `endsOn`. Unboundedness,
 * not sameness, is the actual invariant that makes a daily shift a no-op; these tests pin that
 * down directly against the pure placement-shifting logic, without the Room-backed integration
 * [RoutineBulkCompletionTest] already covers for the ordinary (unbounded) case.
 */
class ShiftRoutineScheduleUseCaseTest {
    private val cutover = LocalDate(2026, 12, 6)

    @Test
    fun `a bounded daily placement shifts both startsOn and endsOn, never a no-op`() {
        val placement = placement("walking", RecurrencePattern.Daily, LocalDate(2026, 12, 1), LocalDate(2026, 12, 31))

        val result = shiftRoutinePlacements(listOf(placement), cutover)

        check(result is AppResult.Success)
        val shifted = result.value.single()
        assertEquals(LocalDate(2026, 12, 7), shifted.startsOn)
        assertEquals(LocalDate(2027, 1, 1), shifted.endsOn)
    }

    @Test
    fun `an unbounded daily placement is still correctly rejected as a no-op`() {
        val placement = placement("walking", RecurrencePattern.Daily, LocalDate(2026, 12, 1), endsOn = null)

        val result = shiftRoutinePlacements(listOf(placement), cutover)

        assertTrue(result is AppResult.Failure)
    }

    @Test
    fun `a bounded EveryNDays placement shifts via the canonical recurrence generator`() {
        val pattern = RecurrencePattern.EveryNDays(2)
        val placement = placement("reading", pattern, LocalDate(2026, 12, 1), LocalDate(2026, 12, 20))

        val result = shiftRoutinePlacements(listOf(placement), cutover)

        check(result is AppResult.Success)
        val shifted = result.value.single()
        // Occurrences from Dec 1 every 2 days land on Dec 7 next (odd offset from cutover's own Dec
        // 6), shifted forward by one day to Dec 8 - matches RoutineBulkCompletionTest's own
        // EveryNDays(2) expectation for the same cutover/anchor shape.
        assertEquals(LocalDate(2026, 12, 8), shifted.startsOn)
        assertEquals(LocalDate(2026, 12, 21), shifted.endsOn)
    }

    @Test
    fun `weekly placements shift across Sunday and preserve their identities and gaps`() {
        val starts = LocalDate(2026, 12, 1)
        val sunday = placement("walk", RecurrencePattern.Weekly(setOf(DayOfWeek.SUNDAY)), starts, null)
        val tuesday = placement("swim", RecurrencePattern.Weekly(setOf(DayOfWeek.TUESDAY)), starts, null)
        val result = shiftRoutinePlacements(listOf(sunday, tuesday), cutover)
        check(result is AppResult.Success)

        assertEquals(
            listOf(
                sunday.copy(
                    pattern = RecurrencePattern.Weekly(setOf(DayOfWeek.MONDAY)),
                    startsOn = LocalDate(2026, 12, 7),
                ),
                tuesday.copy(
                    pattern = RecurrencePattern.Weekly(setOf(DayOfWeek.WEDNESDAY)),
                    startsOn = LocalDate(2026, 12, 9),
                ),
            ),
            result.value,
        )
    }

    private fun placement(
        sourceId: String,
        pattern: RecurrencePattern,
        startsOn: LocalDate,
        endsOn: LocalDate?,
    ): CompositionPlacement =
        CompositionPlacement(
            id = "placement-$sourceId",
            sourceType = ExecutableKind.ACTIVITY,
            sourceId = sourceId,
            ruleId = null,
            pattern = pattern,
            startsOn = startsOn,
            endsOn = endsOn,
            time = null,
        )
}
