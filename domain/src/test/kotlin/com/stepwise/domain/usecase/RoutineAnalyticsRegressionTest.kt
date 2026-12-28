package com.stepwise.domain.usecase

import com.stepwise.core.calculation.ActivityStats
import com.stepwise.core.calculation.PeriodKind
import com.stepwise.core.calculation.PeriodRange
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
import com.stepwise.core.model.Metric
import com.stepwise.core.model.MetricId
import com.stepwise.core.model.RoutineTimeTracking
import com.stepwise.core.model.SessionId
import com.stepwise.core.model.SyncMetadata
import com.stepwise.core.model.UserId
import com.stepwise.domain.fake.FakeActivityRepository
import com.stepwise.domain.fake.FakeCompositionRepository
import com.stepwise.domain.fake.FakeHabitRepository
import com.stepwise.domain.fake.FakeMetricRepository
import com.stepwise.domain.fake.FakeRecurrenceOccurrenceRepository
import com.stepwise.domain.fake.FakeRecurrenceRuleRepository
import com.stepwise.domain.fake.FakeSessionRepository
import com.stepwise.domain.fake.FakeTaskRepository
import com.stepwise.domain.repository.CompositionBatchTransaction
import com.stepwise.domain.repository.CompositionUndoEntry
import com.stepwise.domain.repository.CompositionUndoRepository
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDate
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import kotlin.time.Instant

/**
 * R-AC5's named strategy (`ARCHITECTURE.md` §604) and ADR-023 rule 2 ("A parent has no
 * independent execution outcome that could add actual time, metrics or progress") plus its own
 * Alternatives claim ("a child occurrence shown through two groups still contributes only
 * once"). [GetActivityStatsUseCase]/[GetSessionHistoryUseCase] read Sessions purely by
 * `(sourceType, sourceId)`, with no notion of composition membership at all - this is a
 * regression guard against a future change introducing a composition-keyed fact or duplicate
 * write, not a test of new behavior (`MarkRoutineChildUseCase` already routes every write through
 * the child's own `CompletionTarget.sessionId()`, never the composition's own id).
 */
class RoutineAnalyticsRegressionTest {
    private val owner = UserId("owner")
    private val date = LocalDate(2026, 12, 7)
    private val epoch = Instant.fromEpochMilliseconds(0)
    private val allTime = PeriodRange(start = null, end = date, kind = PeriodKind.ALL_TIME)
    private val sessions = FakeSessionRepository()
    private val duration = MetricId("duration")
    private val metrics = FakeMetricRepository().apply { seed(Metric(duration, DURATION_MINUTES_METRIC_KEY, "min")) }
    private val walking =
        CompositionPlacement(
            id = "walking-placement",
            sourceType = ExecutableKind.ACTIVITY,
            sourceId = "walking",
            ruleId = null,
            pattern = null,
            startsOn = date,
            endsOn = null,
            time = null,
        )

    @Test
    fun `a routine child's single session contributes to activity stats exactly once`() =
        runTest {
            val compositions = routine("routine", walking)
            val mark = markUseCase(compositions)
            val target = target(compositions, "routine")

            val marked = mark.execute(MarkRoutineChildCommand(owner, "routine", date, target, ExecutionStatus.DONE))
            check(marked is AppResult.Success)

            assertEquals(1, statsFor("walking").sessionCount)
        }

    @Test
    fun `the same activity shown through two routines still contributes only once`() =
        runTest {
            val first = Composition("routine-a", CompositionKind.ROUTINE, listOf(revision(walking)))
            val second = Composition("routine-b", CompositionKind.ROUTINE, listOf(revision(walking)))
            val compositions = FakeCompositionRepository(mapOf(owner to listOf(first, second)))
            val mark = markUseCase(compositions)
            val targetA = target(compositions, "routine-a")
            val targetB = target(compositions, "routine-b")
            assertEquals(targetA.sessionId(), targetB.sessionId())

            val markedA =
                mark.execute(MarkRoutineChildCommand(owner, "routine-a", date, targetA, ExecutionStatus.DONE))
            check(markedA is AppResult.Success)
            val markedB =
                mark.execute(MarkRoutineChildCommand(owner, "routine-b", date, targetB, ExecutionStatus.DONE))
            check(markedB is AppResult.Success)

            assertEquals(1, statsFor("walking").sessionCount)
        }

    @Test
    fun `a routine's own composition id is never a valid analytics source`() =
        runTest {
            val compositions = routine("routine", walking)
            val mark = markUseCase(compositions)
            val target = target(compositions, "routine")
            val marked = mark.execute(MarkRoutineChildCommand(owner, "routine", date, target, ExecutionStatus.DONE))
            check(marked is AppResult.Success)

            assertEquals(0, statsFor("routine").sessionCount)
        }

    @Test
    fun `a planned routine mark can be corrected without creating measured minutes`() =
        runTest {
            val planned = walking.copy(timeTracking = RoutineTimeTracking.PLANNED, plannedMinutes = 60)
            val compositions = routine("routine", planned)
            val mark = markUseCase(compositions)
            val target = target(compositions, "routine")
            val done = MarkRoutineChildCommand(owner, "routine", date, target, ExecutionStatus.DONE)

            check(mark.execute(done) is AppResult.Success)
            check(mark.execute(done) is AppResult.Success)
            val credit = sessions.getMetricValuesForSession(target.sessionId())
            check(credit is AppResult.Success)
            assertTrue(credit.value.single().hasPlannedDurationOnly(duration))
            assertEquals(60.0, credit.value.single().plannedValue)

            check(mark.execute(done.copy(status = ExecutionStatus.PARTIAL)) is AppResult.Success)
            val corrected = sessions.getMetricValuesForSession(target.sessionId())
            check(corrected is AppResult.Success)
            assertTrue(corrected.value.all { it.sync.isDeleted })
        }

    private fun revision(vararg placements: CompositionPlacement): CompositionRevision =
        CompositionRevision(date, "Routine", placements.toList())

    private fun routine(
        id: String,
        vararg placements: CompositionPlacement,
    ): FakeCompositionRepository {
        val composition = Composition(id, CompositionKind.ROUTINE, listOf(revision(*placements)))
        return FakeCompositionRepository(mapOf(owner to listOf(composition)))
    }

    private fun daysUseCase(compositions: FakeCompositionRepository): GetCompositionDayUseCase =
        GetCompositionDayUseCase(
            compositions,
            ResolveOccurrencesUseCase(FakeRecurrenceRuleRepository(), FakeRecurrenceOccurrenceRepository()),
        )

    private suspend fun target(
        compositions: FakeCompositionRepository,
        compositionId: String,
    ): CompletionTarget {
        val result = daysUseCase(compositions).execute(owner, compositionId, date)
        check(result is AppResult.Success)
        return checkNotNull(result.value).scheduledChildren.single().target
    }

    private fun markUseCase(compositions: FakeCompositionRepository): MarkRoutineChildUseCase {
        val taskRepository = FakeTaskRepository()
        val activityRepository = FakeActivityRepository()
        activityRepository.seed(walkingActivity())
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
                clock = FakeClock(epoch),
                domainEventBus = events,
            )
        return MarkRoutineChildUseCase(
            daysUseCase(compositions),
            complete,
            sessions,
            NoOpUndoRepository,
            NoOpBatchTransaction,
            events,
            RoutinePlannedTime(metrics),
        )
    }

    private suspend fun statsFor(sourceId: String): ActivityStats {
        val taskRepository = FakeTaskRepository()
        val activityRepository = FakeActivityRepository()
        activityRepository.seed(walkingActivity())
        val habitRepository = FakeHabitRepository()
        val history = GetSessionHistoryUseCase(taskRepository, activityRepository, habitRepository, sessions)
        val stats = GetActivityStatsUseCase(history, sessions)
        val result = stats.execute(owner, ExecutableKind.ACTIVITY, sourceId, allTime)
        check(result is AppResult.Success)
        return result.value
    }

    private fun walkingActivity(): Activity =
        Activity(
            id = ActivityId("walking"),
            userId = owner,
            lifeAreaId = null,
            title = "walking",
            icon = null,
            archived = false,
            sync = SyncMetadata(epoch, 1, null),
        )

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
