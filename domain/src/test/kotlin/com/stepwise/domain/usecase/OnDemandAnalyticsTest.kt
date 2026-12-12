package com.stepwise.domain.usecase

import com.stepwise.core.common.AppResult
import com.stepwise.core.common.DomainEventBusImpl
import com.stepwise.core.common.FakeClock
import com.stepwise.core.common.FakeIdGenerator
import com.stepwise.core.model.Activity
import com.stepwise.core.model.ActivityId
import com.stepwise.core.model.Composition
import com.stepwise.core.model.CompositionKind
import com.stepwise.core.model.CompositionPlacement
import com.stepwise.core.model.CompositionRevision
import com.stepwise.core.model.ExecutableKind
import com.stepwise.core.model.ExecutionStatus
import com.stepwise.core.model.SessionId
import com.stepwise.core.model.SyncMetadata
import com.stepwise.core.model.UserId
import com.stepwise.domain.fake.FakeActivityRepository
import com.stepwise.domain.fake.FakeCompositionRepository
import com.stepwise.domain.fake.FakeHabitRepository
import com.stepwise.domain.fake.FakeRecurrenceOccurrenceRepository
import com.stepwise.domain.fake.FakeRecurrenceRuleRepository
import com.stepwise.domain.fake.FakeSessionRepository
import com.stepwise.domain.fake.FakeTaskRepository
import com.stepwise.domain.repository.CompositionBatchTransaction
import com.stepwise.domain.repository.CompositionUndoEntry
import com.stepwise.domain.repository.CompositionUndoRepository
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import kotlin.time.Instant

/**
 * P5's named strategy (`ARCHITECTURE.md` §620) / ADR-023 rule 2: "Unscheduled and unused
 * on-demand actions do not count as missed." `ProgrammeProjectionTest`'s own
 * `period history separates optional work from planned adherence and reflects deletion` already
 * proves a *completed* on-demand action lands in recorded effort without touching adherence -
 * this file closes the one angle that test doesn't cover: an on-demand action left completely
 * untouched (never marked at all), and two on-demand actions completed independently never
 * cross-contaminate each other's or the scheduled sibling's counts.
 */
class OnDemandAnalyticsTest {
    private val owner = UserId("owner")
    private val day = LocalDate(2026, 12, 7)
    private val periodEnd = LocalDate(2026, 12, 8)

    private val scheduled =
        CompositionPlacement(
            id = "scheduled-walking",
            sourceType = ExecutableKind.ACTIVITY,
            sourceId = "walking",
            ruleId = null,
            pattern = null,
            startsOn = day,
            endsOn = null,
            time = null,
        )

    private val onDemandA =
        CompositionPlacement(
            id = "on-demand-stretching",
            sourceType = ExecutableKind.ACTIVITY,
            sourceId = "stretching",
            ruleId = null,
            pattern = null,
            startsOn = null,
            endsOn = null,
            time = null,
        )

    private val onDemandB =
        CompositionPlacement(
            id = "on-demand-breathing",
            sourceType = ExecutableKind.ACTIVITY,
            sourceId = "breathing",
            ruleId = null,
            pattern = null,
            startsOn = null,
            endsOn = null,
            time = null,
        )

    @Test
    fun `an untouched on-demand child contributes to neither adherence nor recorded effort`() =
        runTest {
            val programme = programmeWith(scheduled, onDemandA)
            val history = historyUseCase(programme)

            val result = history.execute(owner, programme.id, day..periodEnd, TimeZone.UTC)

            check(result is AppResult.Success)
            // Only the scheduled sibling is pending - the untouched on-demand action is simply
            // absent from both the adherence tally and the recorded-effort set, never "missed".
            assertEquals(CompositionAdherence(done = 0, partial = 0, missed = 0, pending = 1), result.value.adherence)
            assertTrue(result.value.recordedExecutionIds.isEmpty())
            assertTrue(result.value.days.all { it.onDemand.isEmpty() })
        }

    @Test
    fun `two independently completed on-demand children are both recorded without inflating adherence`() =
        runTest {
            val programme = programmeWith(scheduled, onDemandA, onDemandB)
            val compositions = FakeCompositionRepository(mapOf(owner to listOf(programme)))
            val sessions = FakeSessionRepository()
            val days = daysUseCase(compositions)
            val mark = markUseCase(compositions, sessions)
            val targetA = CompletionTarget.OneOff(ExecutableKind.ACTIVITY, onDemandA.sourceId, day)
            val targetB = CompletionTarget.OneOff(ExecutableKind.ACTIVITY, onDemandB.sourceId, day)
            check(markOnDemand(mark, programme.id, targetA, ExecutionStatus.DONE) is AppResult.Success)
            check(markOnDemand(mark, programme.id, targetB, ExecutionStatus.PARTIAL) is AppResult.Success)
            val history = GetCompositionPeriodHistoryUseCase(days, outcomeUseCase(days, sessions), clock())

            val result = history.execute(owner, programme.id, day..periodEnd, TimeZone.UTC)

            check(result is AppResult.Success)
            // The scheduled child is still untouched (pending) - neither on-demand completion
            // changes that count, and both on-demand facts show up as effort, not adherence.
            assertEquals(CompositionAdherence(done = 0, partial = 0, missed = 0, pending = 1), result.value.adherence)
            assertEquals(setOf(targetA.sessionId(), targetB.sessionId()), result.value.recordedExecutionIds)
            val firstDay = result.value.days.first()
            val recordedStatuses = firstDay.onDemand.associate { it.target.sourceId to it.status }
            val expected = mapOf("stretching" to ExecutionStatus.DONE, "breathing" to ExecutionStatus.PARTIAL)
            assertEquals(expected, recordedStatuses)
        }

    private suspend fun markOnDemand(
        mark: MarkProgrammeChildUseCase,
        programmeId: String,
        target: CompletionTarget.OneOff,
        status: ExecutionStatus,
    ) = mark.execute(MarkProgrammeChildCommand(owner, programmeId, target.date, target, status))

    private fun programmeWith(vararg placements: CompositionPlacement): Composition {
        val revision = CompositionRevision(day, "Programme", placements.toList())
        return Composition("programme", CompositionKind.PROGRAMME, listOf(revision))
    }

    private fun clock() = FakeClock(Instant.parse("2026-12-07T06:00:00Z"))

    private fun daysUseCase(compositions: FakeCompositionRepository): GetCompositionDayUseCase {
        val occurrences =
            ResolveOccurrencesUseCase(FakeRecurrenceRuleRepository(), FakeRecurrenceOccurrenceRepository())
        return GetCompositionDayUseCase(compositions, occurrences)
    }

    private fun outcomeUseCase(
        days: GetCompositionDayUseCase,
        sessions: FakeSessionRepository,
    ) = GetCompositionOutcomeUseCase(days, sessions, clock())

    private fun historyUseCase(programme: Composition): GetCompositionPeriodHistoryUseCase {
        val compositions = FakeCompositionRepository(mapOf(owner to listOf(programme)))
        val sessions = FakeSessionRepository()
        val days = daysUseCase(compositions)
        return GetCompositionPeriodHistoryUseCase(days, outcomeUseCase(days, sessions), clock())
    }

    private fun markUseCase(
        compositions: FakeCompositionRepository,
        sessions: FakeSessionRepository,
    ): MarkProgrammeChildUseCase {
        val taskRepository = FakeTaskRepository()
        val activityRepository = FakeActivityRepository()
        listOf("walking", "stretching", "breathing").forEach { id ->
            activityRepository.seed(
                Activity(
                    id = ActivityId(id),
                    userId = owner,
                    lifeAreaId = null,
                    title = id,
                    icon = null,
                    archived = false,
                    sync = SyncMetadata(Instant.fromEpochMilliseconds(0), 1, null),
                ),
            )
        }
        val habitRepository = FakeHabitRepository()
        val events = DomainEventBusImpl()
        val complete =
            CompleteOccurrenceUseCase(
                metricResolver = MetricResolver(taskRepository, activityRepository, habitRepository),
                recurrenceRuleRepository = FakeRecurrenceRuleRepository(),
                recurrenceOccurrenceRepository = FakeRecurrenceOccurrenceRepository(),
                sessionRepository = sessions,
                taskRepository = taskRepository,
                idGenerator = FakeIdGenerator(),
                clock = clock(),
                domainEventBus = events,
            )
        val days = daysUseCase(compositions)
        return MarkProgrammeChildUseCase(days, complete, sessions, NoOpUndoRepository, NoOpBatchTransaction, events)
    }

    private object NoOpBatchTransaction : CompositionBatchTransaction {
        override suspend fun <T> run(block: suspend () -> AppResult<T>): AppResult<T> = block()
    }

    private object NoOpUndoRepository : CompositionUndoRepository {
        override suspend fun record(
            userId: UserId,
            batchId: String,
            entries: List<CompositionUndoEntry>,
        ): AppResult<Unit> = AppResult.Success(Unit)

        override suspend fun entries(
            userId: UserId,
            batchId: String,
        ): AppResult<List<CompositionUndoEntry>> = AppResult.Success(emptyList())

        override suspend fun wasUndone(
            userId: UserId,
            sessionId: SessionId,
        ): AppResult<Boolean> = AppResult.Success(false)

        override suspend fun consume(
            userId: UserId,
            batchId: String,
            sessionId: SessionId,
        ): AppResult<Unit> = AppResult.Success(Unit)
    }
}
