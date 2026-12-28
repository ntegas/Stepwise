package com.stepwise.domain.usecase

import com.stepwise.core.common.AppError
import com.stepwise.core.common.AppResult
import com.stepwise.core.model.Composition
import com.stepwise.core.model.CompositionKind
import com.stepwise.core.model.CompositionPlacement
import com.stepwise.core.model.CompositionRevision
import com.stepwise.core.model.ExecutableKind
import com.stepwise.core.model.OccurrenceIdentity
import com.stepwise.core.model.RecurrenceOccurrence
import com.stepwise.core.model.RecurrencePattern
import com.stepwise.core.model.RecurrenceRule
import com.stepwise.core.model.RecurrenceRuleId
import com.stepwise.core.model.SyncMetadata
import com.stepwise.core.model.UserId
import com.stepwise.domain.fake.FakeCompositionRepository
import com.stepwise.domain.fake.FakeRecurrenceOccurrenceRepository
import com.stepwise.domain.fake.FakeRecurrenceRuleRepository
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDate
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import kotlin.time.Instant

class RoutineRecurrenceTest {
    private val owner = UserId("owner")
    private val firstDay = LocalDate(2026, 12, 4)
    private val secondDay = LocalDate(2026, 12, 5)
    private val thirdDay = LocalDate(2026, 12, 6)
    private val sync = SyncMetadata(Instant.fromEpochMilliseconds(0), 1, null)
    private val ruleId = RecurrenceRuleId("rule")
    private val rules = FakeRecurrenceRuleRepository()
    private val occurrences = FakeRecurrenceOccurrenceRepository()
    private val recurring =
        CompositionPlacement(
            id = "alternate",
            sourceType = ExecutableKind.ACTIVITY,
            sourceId = "walking",
            ruleId = ruleId,
            pattern = RecurrencePattern.EveryNDays(2),
            startsOn = firstDay,
            endsOn = null,
            time = null,
        )

    @Test
    fun `a historical snapshot cannot resolve a rule owned by another user`() =
        runTest {
            seedLiveRule(UserId("another-owner"))
            val useCase = useCase(CompositionRevision(firstDay, "Routine", listOf(recurring)))

            val result = useCase.execute(owner, "routine", firstDay)

            check(result is AppResult.Failure)
            check(result.error is AppError.Auth)
        }

    @Test
    fun `historical revision uses its frozen schedule and excludes optional actions`() =
        runTest {
            seedLiveRule()
            val dated = recurring.copy(id = "dated", sourceId = "reading", ruleId = null, pattern = null)
            val optional = dated.copy(id = "optional", sourceId = "cycling", startsOn = null)
            val initial = CompositionRevision(firstDay, "Original", listOf(dated, recurring, optional))
            val daily = recurring.copy(pattern = RecurrencePattern.Daily)
            val updated = CompositionRevision(thirdDay, "Revised", listOf(daily))
            val useCase = useCase(initial, updated)

            val first = scheduledDay(useCase, firstDay)
            val second = scheduledDay(useCase, secondDay)
            val third = scheduledDay(useCase, thirdDay)

            assertEquals(listOf("dated", "alternate"), first.scheduledChildren.map { it.placement.id })
            assertEquals("Original", second.title)
            assertEquals(emptyList<ScheduledChild>(), second.scheduledChildren)
            assertEquals("Revised", third.title)
            assertEquals(listOf("alternate"), third.scheduledChildren.map { it.placement.id })
        }

    @Test
    fun `two same-day placements cannot silently share a one-off execution target`() =
        runTest {
            val dated = recurring.copy(ruleId = null, pattern = null)
            val revision = CompositionRevision(firstDay, "Routine", listOf(dated, dated.copy(id = "duplicate")))
            val useCase = useCase(revision)

            val result = useCase.execute(owner, "routine", firstDay)

            check(result is AppResult.Failure)
            assertEquals("Two placements share one execution target", result.error.message)
        }

    @Test
    fun `a moved child appears on its display date and keeps its original target date`() =
        runTest {
            seedLiveRule()
            occurrences.seed(
                RecurrenceOccurrence(
                    id = OccurrenceIdentity.deterministicId(ruleId, firstDay),
                    recurrenceRuleId = ruleId,
                    occurrenceDate = firstDay,
                    rescheduledToDate = secondDay,
                    skipped = false,
                    sessionId = null,
                    sync = sync,
                ),
            )
            val useCase = useCase(CompositionRevision(firstDay, "Routine", listOf(recurring)))

            assertEquals(emptyList<ScheduledChild>(), scheduledDay(useCase, firstDay).scheduledChildren)
            val target = scheduledDay(useCase, secondDay).scheduledChildren.single().target
            assertEquals(CompletionTarget.Recurring(ExecutableKind.ACTIVITY, "walking", firstDay, ruleId), target)
        }

    private fun useCase(vararg revisions: CompositionRevision): GetCompositionDayUseCase {
        val group = Composition("routine", CompositionKind.ROUTINE, revisions.toList())
        val repository = FakeCompositionRepository(mapOf(owner to listOf(group)))
        return GetCompositionDayUseCase(repository, ResolveOccurrencesUseCase(rules, occurrences))
    }

    private suspend fun scheduledDay(
        useCase: GetCompositionDayUseCase,
        date: LocalDate,
    ): CompositionDay {
        val result = useCase.execute(owner, "routine", date)
        check(result is AppResult.Success)
        return checkNotNull(result.value)
    }

    private fun seedLiveRule(ruleOwner: UserId = owner) {
        rules.seed(
            RecurrenceRule(
                id = ruleId,
                userId = ruleOwner,
                ownerType = ExecutableKind.ACTIVITY,
                ownerId = "walking",
                pattern = RecurrencePattern.Daily,
                time = null,
                startsOn = firstDay,
                endsOn = null,
                sync = sync,
            ),
        )
    }
}
