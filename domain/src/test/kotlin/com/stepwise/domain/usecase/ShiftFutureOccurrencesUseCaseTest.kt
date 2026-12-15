package com.stepwise.domain.usecase

import com.stepwise.core.common.AppError
import com.stepwise.core.common.AppResult
import com.stepwise.core.common.FakeClock
import com.stepwise.core.common.FakeIdGenerator
import com.stepwise.core.model.ExecutableKind
import com.stepwise.core.model.RecurrencePattern
import com.stepwise.core.model.RecurrenceRule
import com.stepwise.core.model.RecurrenceRuleId
import com.stepwise.core.model.SyncMetadata
import com.stepwise.core.model.UserId
import com.stepwise.domain.fake.DirectCompositionBatchTransaction
import com.stepwise.domain.fake.FakeRecurrenceRuleRepository
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

private val OWNER = UserId("owner-1")
private val OTHER_USER = UserId("owner-2")
private val NOW = LocalDateTime(2026, 12, 15, 12, 0).toInstant(TimeZone.UTC)
private val SYNC = SyncMetadata(updatedAt = NOW, version = 1, deletedAt = null)

/**
 * FIX-10-15 #4 (owner-approved 2026-12-15: "extend ADR-024's mechanism" to plain recurring
 * actions). Mirrors [ShiftRoutineScheduleUseCaseTest]'s own coverage of `shiftable()`/the
 * in-place-vs-split branch, for the [RecurrenceRule]-backed counterpart.
 */
class ShiftFutureOccurrencesUseCaseTest {
    private val ruleRepository = FakeRecurrenceRuleRepository()
    private val idGenerator = FakeIdGenerator()
    private val clock = FakeClock(NOW)
    private val shift =
        ShiftFutureOccurrencesUseCase(ruleRepository, idGenerator, clock, DirectCompositionBatchTransaction)

    private fun rule(
        pattern: RecurrencePattern,
        startsOn: LocalDate,
        endsOn: LocalDate? = null,
    ) = RecurrenceRule(
        id = RecurrenceRuleId("rule-1"),
        userId = OWNER,
        ownerType = ExecutableKind.TASK,
        ownerId = "task-1",
        pattern = pattern,
        time = null,
        startsOn = startsOn,
        endsOn = endsOn,
        sync = SYNC,
    )

    @Test
    fun `shifting from the rule's own first date mutates it in place, no history to protect`() =
        runTest {
            val startsOn = LocalDate(2026, 12, 1)
            ruleRepository.seed(rule(RecurrencePattern.Daily, startsOn))

            val result =
                shift.execute(OWNER, RecurrenceRuleId("rule-1"), startsOn, LocalDate(2026, 12, 10))

            assertTrue(result is AppResult.Success)
            val rules = ruleRepository.observeAll(OWNER).first()
            assertEquals(1, rules.size)
            assertEquals(LocalDate(2026, 12, 10), rules.single().startsOn)
        }

    @Test
    fun `shifting from a later date splits the rule, truncating the old one the day before`() =
        runTest {
            val startsOn = LocalDate(2026, 12, 1)
            ruleRepository.seed(rule(RecurrencePattern.Daily, startsOn, endsOn = LocalDate(2026, 12, 31)))

            val result =
                shift.execute(OWNER, RecurrenceRuleId("rule-1"), LocalDate(2026, 12, 15), LocalDate(2026, 12, 18))

            assertTrue(result is AppResult.Success)
            val rules = ruleRepository.observeAll(OWNER).first().sortedBy { it.startsOn }
            assertEquals(2, rules.size)
            assertEquals(startsOn, rules[0].startsOn)
            assertEquals(LocalDate(2026, 12, 14), rules[0].endsOn)
            assertEquals(LocalDate(2026, 12, 18), rules[1].startsOn)
            assertEquals(LocalDate(2027, 1, 3), rules[1].endsOn)
        }

    @Test
    fun `a Weekly pattern's days rotate by the same delta as the date shift`() =
        runTest {
            val startsOn = LocalDate(2026, 12, 1)
            ruleRepository.seed(
                rule(RecurrencePattern.Weekly(setOf(DayOfWeek.MONDAY, DayOfWeek.WEDNESDAY)), startsOn),
            )

            // A 2-day shift: Monday/Wednesday rotate to Wednesday/Friday.
            val result = shift.execute(OWNER, RecurrenceRuleId("rule-1"), startsOn, startsOn.plusDays(2))

            assertTrue(result is AppResult.Success)
            val shifted =
                ruleRepository
                    .observeAll(OWNER)
                    .first()
                    .single()
                    .pattern
            assertEquals(RecurrencePattern.Weekly(setOf(DayOfWeek.WEDNESDAY, DayOfWeek.FRIDAY)), shifted)
        }

    @Test
    fun `a Monthly pattern is rejected and the rule is left untouched`() =
        runTest {
            val startsOn = LocalDate(2026, 12, 1)
            ruleRepository.seed(rule(RecurrencePattern.Monthly(1), startsOn))

            val result = shift.execute(OWNER, RecurrenceRuleId("rule-1"), startsOn, startsOn.plusDays(5))

            check(result is AppResult.Failure)
            assertEquals("pattern", (result.error as AppError.Validation).field)
            assertEquals(1, ruleRepository.observeAll(OWNER).first().size)
            assertEquals(
                startsOn,
                ruleRepository
                    .observeAll(OWNER)
                    .first()
                    .single()
                    .startsOn,
            )
        }

    @Test
    fun `a Custom RRULE pattern is rejected`() =
        runTest {
            val startsOn = LocalDate(2026, 12, 1)
            ruleRepository.seed(rule(RecurrencePattern.Custom("FREQ=DAILY"), startsOn))

            val result = shift.execute(OWNER, RecurrenceRuleId("rule-1"), startsOn, startsOn.plusDays(5))

            check(result is AppResult.Failure)
            assertEquals("pattern", (result.error as AppError.Validation).field)
        }

    @Test
    fun `toDate at or before fromDate is rejected`() =
        runTest {
            val startsOn = LocalDate(2026, 12, 1)
            ruleRepository.seed(rule(RecurrencePattern.Daily, startsOn))

            val result = shift.execute(OWNER, RecurrenceRuleId("rule-1"), startsOn.plusDays(5), startsOn.plusDays(5))

            check(result is AppResult.Failure)
            assertEquals("toDate", (result.error as AppError.Validation).field)
        }

    @Test
    fun `a fromDate before the rule's own startsOn is rejected`() =
        runTest {
            val startsOn = LocalDate(2026, 12, 10)
            ruleRepository.seed(rule(RecurrencePattern.Daily, startsOn))

            val result = shift.execute(OWNER, RecurrenceRuleId("rule-1"), startsOn.plusDays(-1), startsOn.plusDays(5))

            check(result is AppResult.Failure)
            assertEquals("fromDate", (result.error as AppError.Validation).field)
        }

    @Test
    fun `a caller who does not own the rule is refused`() =
        runTest {
            val startsOn = LocalDate(2026, 12, 1)
            ruleRepository.seed(rule(RecurrencePattern.Daily, startsOn))

            val result = shift.execute(OTHER_USER, RecurrenceRuleId("rule-1"), startsOn, startsOn.plusDays(5))

            check(result is AppResult.Failure)
            assertTrue(result.error is AppError.Auth)
        }

    @Test
    fun `an unknown rule id fails instead of silently doing nothing`() =
        runTest {
            val result =
                shift.execute(OWNER, RecurrenceRuleId("missing"), LocalDate(2026, 12, 1), LocalDate(2026, 12, 5))

            check(result is AppResult.Failure)
            assertNull(ruleRepository.observeAll(OWNER).first().singleOrNull())
        }

    private fun LocalDate.plusDays(days: Int): LocalDate = LocalDate.fromEpochDays(toEpochDays() + days)
}
