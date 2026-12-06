package com.stepwise.domain.usecase

import com.stepwise.core.common.AppError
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
 * [ADR-023](../../../../../../../../../../ADR/ADR-023-routine-programme-composition.md)'s own
 * P1/P2/P4 planned test coverage (FB-W07): a Programme's week-staged content varies by date, an
 * on-demand child is available every day regardless of schedule, and marking either kind of
 * child converges to a real [com.stepwise.core.model.Session] through the same canonical path
 * [MarkRoutineChildUseCase] already uses for Routine.
 *
 * Uses local no-op stand-ins for [CompositionBatchTransaction]/[CompositionUndoRepository] rather
 * than the Room-backed implementations (only those exist today, under `:data`) - the one test
 * path exercised here (marking a brand-new on-demand Session) never reaches the undo/rollback
 * branches those two interfaces exist for, so a trivial stand-in is honest, not a shortcut around
 * real coverage; atomicity/undo themselves stay covered by `:data`'s own Room-backed
 * `RoutineBulkCompletionTest`, which this file does not duplicate.
 */
class ProgrammeProjectionTest {
    private val owner = UserId("owner")
    private val weekOneDay = LocalDate(2026, 12, 7)
    private val weekTwoDay = LocalDate(2026, 12, 14)

    // Week-2-only content: no recurrence rule, startsOn pins it to a specific calendar date -
    // the "dated/staged content for week/month/year" shape §79 names, already supported by
    // GetCompositionDayUseCase.resolveLocalPlacement without any Programme-specific code.
    private val weekTwoOnly =
        CompositionPlacement(
            id = "week-two-strength",
            sourceType = ExecutableKind.ACTIVITY,
            sourceId = "strength",
            ruleId = null,
            pattern = null,
            startsOn = weekTwoDay,
            endsOn = null,
            time = null,
        )

    // No ruleId AND no startsOn at all - GetCompositionDayUseCase.onDemandChildren's own
    // eligibility test - available any day, never "due" or "missed" on a day it's unused.
    private val onDemand =
        CompositionPlacement(
            id = "stretching",
            sourceType = ExecutableKind.ACTIVITY,
            sourceId = "stretching",
            ruleId = null,
            pattern = null,
            startsOn = null,
            endsOn = null,
            time = null,
        )

    @Test
    fun `week-staged content appears only on its own date, never on a different week`() =
        runTest {
            val days = daysUseCase(weekTwoOnly)

            val weekOne = checkNotNull(scheduledDay(days, weekOneDay))
            val weekTwo = checkNotNull(scheduledDay(days, weekTwoDay))

            assertEquals(emptyList<ScheduledChild>(), weekOne.scheduledChildren)
            assertEquals(listOf("week-two-strength"), weekTwo.scheduledChildren.map { it.placement.id })
        }

    @Test
    fun `an on-demand child is available every day and never counts as scheduled`() =
        runTest {
            val days = daysUseCase(onDemand)

            val weekOne = checkNotNull(scheduledDay(days, weekOneDay))
            val weekTwo = checkNotNull(scheduledDay(days, weekTwoDay))

            assertEquals(emptyList<ScheduledChild>(), weekOne.scheduledChildren)
            assertEquals(listOf("stretching"), weekOne.onDemandChildren.map { it.placement.id })
            assertEquals(listOf("stretching"), weekTwo.onDemandChildren.map { it.placement.id })
        }

    @Test
    fun `SaveProgrammeUseCase persists a kind-correct composition the shared read path returns`() =
        runTest {
            val compositions = FakeCompositionRepository()
            val save = SaveProgrammeUseCase(compositions, FakeIdGenerator("programme"), DomainEventBusImpl())
            val command = SaveProgrammeCommand(owner, null, "Strength plan", listOf(weekTwoOnly), TimeZone.UTC)

            val saved = save.execute(command)

            check(saved is AppResult.Success)
            assertEquals("programme-1", saved.value.id)
            val ids = compositions.getProgrammeIds(owner)
            check(ids is AppResult.Success)
            assertEquals(listOf("programme-1"), ids.value)
            val routineIds = compositions.getRoutineIds(owner)
            check(routineIds is AppResult.Success)
            assertTrue(routineIds.value.isEmpty(), "A saved Programme must never also surface as a Routine id")
        }

    @Test
    fun `a Programme with both a scheduled and an on-demand child resolves each independently`() =
        runTest {
            val composition =
                Composition("programme", CompositionKind.PROGRAMME, listOf(revision(weekTwoOnly, onDemand)))
            val compositions = FakeCompositionRepository(mapOf(owner to listOf(composition)))
            val days = daysUseCase(weekTwoOnly, compositions)

            val weekOne = checkNotNull(scheduledDay(days, weekOneDay))
            val weekTwo = checkNotNull(scheduledDay(days, weekTwoDay))

            // Week one: the scheduled child isn't due yet, but the on-demand child is still there
            // regardless - one placement's own eligibility never depends on the other's.
            assertEquals(emptyList<String>(), weekOne.scheduledChildren.map { it.placement.id })
            assertEquals(listOf("stretching"), weekOne.onDemandChildren.map { it.placement.id })
            // Week two: the scheduled child is now due, and the on-demand child is unaffected.
            assertEquals(listOf("week-two-strength"), weekTwo.scheduledChildren.map { it.placement.id })
            assertEquals(listOf("stretching"), weekTwo.onDemandChildren.map { it.placement.id })
        }

    @Test
    fun `GetProgrammeDaysUseCase reports the outcome ADR-023's own P4 criterion names`() =
        runTest {
            val composition = Composition("programme", CompositionKind.PROGRAMME, listOf(revision(weekTwoOnly)))
            val compositions = FakeCompositionRepository(mapOf(owner to listOf(composition)))
            val sessions = FakeSessionRepository()
            // Epoch 0 is long before weekTwoDay, so `date < clock.todayIn(timeZone)` is false -
            // the same way to get a non-past day this file already uses in markUseCase below.
            val clock = FakeClock(Instant.fromEpochMilliseconds(0))
            val days = daysUseCase(weekTwoOnly, compositions)
            val outcomes = GetCompositionOutcomeUseCase(days, sessions, clock)
            val programmeDays = GetProgrammeDaysUseCase(compositions, days, outcomes, clock)

            val beforeMarking = programmeDays.execute(owner, weekTwoDay, TimeZone.UTC)
            check(beforeMarking is AppResult.Success)
            val dayBefore = checkNotNull(beforeMarking.value.singleOrNull { it.day.compositionId == "programme" })
            assertEquals(CompositionOutcome.PENDING, dayBefore.outcome)

            val mark = markUseCase(compositions, sessions)
            val targetDay = checkNotNull(scheduledDay(days, weekTwoDay))
            val target = targetDay.scheduledChildren.single().target
            val marked =
                mark.execute(MarkProgrammeChildCommand(owner, "programme", weekTwoDay, target, ExecutionStatus.DONE))
            check(marked is AppResult.Success)

            val afterMarking = programmeDays.execute(owner, weekTwoDay, TimeZone.UTC)
            check(afterMarking is AppResult.Success)
            val dayAfter = checkNotNull(afterMarking.value.singleOrNull { it.day.compositionId == "programme" })
            assertEquals(CompositionOutcome.DONE, dayAfter.outcome)
            assertEquals(listOf(ExecutionStatus.DONE), dayAfter.children.map { it.status })
        }

    @Test
    fun `marking an on-demand child Done records a real Session through the canonical path`() =
        runTest {
            val composition = Composition("programme", CompositionKind.PROGRAMME, listOf(revision(onDemand)))
            val compositions = FakeCompositionRepository(mapOf(owner to listOf(composition)))
            val sessions = FakeSessionRepository()
            val mark = markUseCase(compositions, sessions)
            val days = daysUseCase(onDemand, compositions)
            val target = checkNotNull(scheduledDay(days, weekOneDay)).onDemandChildren.single().target

            val result =
                mark.execute(MarkProgrammeChildCommand(owner, "programme", weekOneDay, target, ExecutionStatus.DONE))

            check(result is AppResult.Success)
            val stored = sessions.getById(target.sessionId())
            check(stored is AppResult.Success)
            assertEquals(ExecutionStatus.DONE, checkNotNull(stored.value).status)
        }

    @Test
    fun `another owner cannot replace an existing on-demand execution at the same target`() =
        runTest {
            val other = UserId("other")
            val programme = Composition("programme", CompositionKind.PROGRAMME, listOf(revision(onDemand)))
            val compositions = FakeCompositionRepository(mapOf(owner to listOf(programme), other to listOf(programme)))
            val sessions = FakeSessionRepository()
            val mark = markUseCase(compositions, sessions)
            val target = CompletionTarget.OneOff(ExecutableKind.ACTIVITY, onDemand.sourceId, weekOneDay)
            val command = MarkProgrammeChildCommand(owner, programme.id, weekOneDay, target, ExecutionStatus.DONE)
            check(mark.execute(command) is AppResult.Success)
            val original = sessions.getById(target.sessionId())

            val result = mark.execute(command.copy(userId = other, status = ExecutionStatus.MISSED))

            check(result is AppResult.Failure)
            assertTrue(result.error is AppError.Auth)
            assertEquals(original, sessions.getById(target.sessionId()))
        }

    @Test
    fun `period history separates optional work from planned adherence and reflects deletion`() =
        runTest {
            val first = revision(onDemand)
            val next = CompositionRevision(weekTwoDay, "Next stage", listOf(weekTwoOnly, onDemand))
            val programme = Composition("programme", CompositionKind.PROGRAMME, listOf(first, next))
            val compositions = FakeCompositionRepository(mapOf(owner to listOf(programme)))
            val sessions = FakeSessionRepository()
            val days = daysUseCase(onDemand, compositions)
            val clock = FakeClock(Instant.parse("2026-12-14T12:00:00Z"))
            val outcomes = GetCompositionOutcomeUseCase(days, sessions, clock)
            val history = GetCompositionPeriodHistoryUseCase(days, outcomes, clock)
            val target = CompletionTarget.OneOff(ExecutableKind.ACTIVITY, onDemand.sourceId, weekOneDay)
            val marked = MarkProgrammeChildCommand(owner, programme.id, weekOneDay, target, ExecutionStatus.DONE)
            check(markUseCase(compositions, sessions).execute(marked) is AppResult.Success)

            val range = weekOneDay..weekTwoDay
            val before = history.execute(owner, programme.id, range, TimeZone.UTC)
            check(before is AppResult.Success)
            assertEquals(
                "Programme",
                before.value.days
                    .first()
                    .title,
            )
            assertEquals(
                "Next stage",
                before.value.days
                    .last()
                    .title,
            )
            assertEquals(CompositionAdherence(done = 0, partial = 0, missed = 0, pending = 1), before.value.adherence)
            assertEquals(setOf(target.sessionId()), before.value.recordedExecutionIds)

            val delete = DeleteSessionUseCase(sessions, clock, DomainEventBusImpl())
            check(delete.execute(owner, target.sessionId()) is AppResult.Success)
            val after = history.execute(owner, programme.id, range, TimeZone.UTC)
            check(after is AppResult.Success)
            assertEquals(before.value.adherence, after.value.adherence)
            assertTrue(after.value.recordedExecutionIds.isEmpty())
        }

    private fun revision(vararg placements: CompositionPlacement) =
        CompositionRevision(weekOneDay, "Programme", placements.toList())

    private fun daysUseCase(
        placement: CompositionPlacement,
        compositions: FakeCompositionRepository =
            FakeCompositionRepository(
                mapOf(
                    owner to
                        listOf(Composition("programme", CompositionKind.PROGRAMME, listOf(revision(placement)))),
                ),
            ),
    ): GetCompositionDayUseCase =
        GetCompositionDayUseCase(
            compositions,
            ResolveOccurrencesUseCase(FakeRecurrenceRuleRepository(), FakeRecurrenceOccurrenceRepository()),
        )

    private suspend fun scheduledDay(
        useCase: GetCompositionDayUseCase,
        date: LocalDate,
    ): CompositionDay? {
        val result = useCase.execute(owner, "programme", date)
        check(result is AppResult.Success)
        return result.value
    }

    private fun markUseCase(
        compositions: FakeCompositionRepository,
        sessions: FakeSessionRepository,
    ): MarkProgrammeChildUseCase {
        val taskRepository = FakeTaskRepository()
        val activityRepository = FakeActivityRepository()
        listOf("stretching", "strength").forEach { id ->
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
                clock = FakeClock(Instant.fromEpochMilliseconds(0)),
                domainEventBus = events,
            )
        val days =
            GetCompositionDayUseCase(
                compositions,
                ResolveOccurrencesUseCase(FakeRecurrenceRuleRepository(), FakeRecurrenceOccurrenceRepository()),
            )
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
