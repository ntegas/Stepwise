package com.stepwise.domain.usecase

import com.stepwise.core.common.AppError
import com.stepwise.core.common.AppResult
import com.stepwise.core.common.FakeClock
import com.stepwise.core.model.Composition
import com.stepwise.core.model.CompositionKind
import com.stepwise.core.model.CompositionPlacement
import com.stepwise.core.model.CompositionRevision
import com.stepwise.core.model.ExecutableKind
import com.stepwise.core.model.ExecutionStatus
import com.stepwise.core.model.Session
import com.stepwise.core.model.SessionIdentity
import com.stepwise.core.model.SyncMetadata
import com.stepwise.core.model.UserId
import com.stepwise.domain.fake.FakeCompositionRepository
import com.stepwise.domain.fake.FakeRecurrenceOccurrenceRepository
import com.stepwise.domain.fake.FakeRecurrenceRuleRepository
import com.stepwise.domain.fake.FakeSessionRepository
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import kotlin.time.Instant

class RoutineStatusTest {
    private val now = Instant.parse("2026-12-05T12:00:00Z")
    private val clock = FakeClock(now)
    private val owner = UserId("owner")
    private val date = LocalDate(2026, 12, 5)
    private val sessions = FakeSessionRepository()

    @Test
    fun `a fact attached to the target key with a different date cannot count for this day`() =
        runTest {
            val useCase = useCase(placement("walking"))
            saveSession("walking", ExecutionStatus.DONE, recordedOn = LocalDate(2026, 12, 6))

            val result = useCase.execute(owner, "routine", date, TimeZone.UTC)

            check(result is AppResult.Failure)
            check(result.error is AppError.Validation)
        }

    @Test
    fun `group outcome updates from pending to partial and done using child sessions`() =
        runTest {
            val useCase = useCase(placement("walking"), placement("reading"))
            assertEquals(CompositionOutcome.PENDING, outcome(useCase))

            saveSession("walking", ExecutionStatus.PARTIAL)
            assertEquals(CompositionOutcome.PARTIAL, outcome(useCase))

            saveSession("walking", ExecutionStatus.DONE)
            saveSession("reading", ExecutionStatus.DONE)
            assertEquals(CompositionOutcome.DONE, outcome(useCase))
        }

    @Test
    fun `routine list loads the active revision and keeps child outcomes in order`() =
        runTest {
            val walking = placement("walking")
            val reading = placement("reading")
            val revision = CompositionRevision(date, "Morning", listOf(walking, reading))
            val tomorrow = LocalDate(2026, 12, 6)
            val future = CompositionRevision(tomorrow, "Tomorrow", emptyList())
            val routine = Composition("routine", CompositionKind.ROUTINE, listOf(revision, future))
            val programme = Composition("programme", CompositionKind.PROGRAMME, listOf(revision))
            val repository = FakeCompositionRepository(mapOf(owner to listOf(routine, programme)))
            val resolver =
                ResolveOccurrencesUseCase(FakeRecurrenceRuleRepository(), FakeRecurrenceOccurrenceRepository())
            val days = GetCompositionDayUseCase(repository, resolver)
            val useCase =
                GetRoutineDaysUseCase(repository, days, GetCompositionOutcomeUseCase(days, sessions, clock), clock)
            saveSession("walking", ExecutionStatus.PARTIAL)

            val result = useCase.execute(owner, date, TimeZone.UTC)

            check(result is AppResult.Success)
            val today = result.value.single()
            assertEquals("Morning", today.day.title)
            assertEquals(CompositionOutcome.PARTIAL, today.outcome)
            assertEquals(listOf(walking, reading), today.children.map { it.child.placement })
            assertEquals(listOf(ExecutionStatus.PARTIAL, null), today.children.map { it.status })
        }

    @Test
    fun `only an elapsed nonempty scheduled day with no execution is missed`() =
        runTest {
            val scheduled = useCase(placement("walking"))
            val optional = useCase(placement("reading").copy(startsOn = null))
            clock.advanceTo(Instant.parse("2026-12-06T12:00:00Z"))

            assertEquals(CompositionOutcome.MISSED, outcome(scheduled))
            assertEquals(CompositionOutcome.EMPTY, outcome(optional))

            saveSession("walking", ExecutionStatus.CANCELLED)
            assertEquals(CompositionOutcome.EMPTY, outcome(scheduled))
        }

    @Test
    fun `elapsed unresolved actions follow the same missed rule as the day outcome`() =
        runTest {
            val days = dayUseCase(placement("walking"))
            val outcomes = GetCompositionOutcomeUseCase(days, sessions, clock)
            val history = GetCompositionPeriodHistoryUseCase(days, outcomes, clock)
            saveSession("walking", ExecutionStatus.IN_PROGRESS)
            clock.advanceTo(Instant.parse("2026-12-06T12:00:00Z"))

            val result = history.execute(owner, "routine", date..date, TimeZone.UTC)

            check(result is AppResult.Success)
            assertEquals(
                CompositionOutcome.MISSED,
                result.value.days
                    .single()
                    .outcome,
            )
            assertEquals(CompositionAdherence(done = 0, partial = 0, missed = 1, pending = 0), result.value.adherence)
            assertEquals(
                ExecutionStatus.IN_PROGRESS,
                result.value.days
                    .single()
                    .children
                    .single()
                    .status,
            )
        }

    private fun useCase(vararg placements: CompositionPlacement): GetCompositionOutcomeUseCase =
        GetCompositionOutcomeUseCase(dayUseCase(*placements), sessions, clock)

    private fun dayUseCase(vararg placements: CompositionPlacement): GetCompositionDayUseCase {
        val revision = CompositionRevision(date, "Routine", placements.toList())
        val composition = Composition("routine", CompositionKind.ROUTINE, listOf(revision))
        val repository = FakeCompositionRepository(mapOf(owner to listOf(composition)))
        val resolver = ResolveOccurrencesUseCase(FakeRecurrenceRuleRepository(), FakeRecurrenceOccurrenceRepository())
        return GetCompositionDayUseCase(repository, resolver)
    }

    private fun placement(sourceId: String): CompositionPlacement =
        CompositionPlacement("placement-$sourceId", ExecutableKind.ACTIVITY, sourceId, null, null, date, null, null)

    private suspend fun outcome(useCase: GetCompositionOutcomeUseCase): CompositionOutcome? {
        val result = useCase.execute(owner, "routine", date, TimeZone.UTC)
        check(result is AppResult.Success)
        return result.value
    }

    private suspend fun saveSession(
        sourceId: String,
        status: ExecutionStatus,
        recordedOn: LocalDate = date,
    ) {
        val id = SessionIdentity.deterministicId(ExecutableKind.ACTIVITY, sourceId, date)
        val session =
            Session(
                id = id,
                userId = owner,
                sourceType = ExecutableKind.ACTIVITY,
                sourceId = sourceId,
                date = recordedOn,
                status = status,
                clientEventId = id.value,
                notes = null,
                sync = SyncMetadata(now, 1, null),
            )
        assertEquals(AppResult.Success(Unit), sessions.upsertSessionWithMetricValues(session, emptyList()))
    }
}
