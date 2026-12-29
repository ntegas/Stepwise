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
import com.stepwise.core.model.Session
import com.stepwise.core.model.SessionIdentity
import com.stepwise.core.model.SyncMetadata
import com.stepwise.core.model.UserId
import com.stepwise.domain.fake.FakeActivityRepository
import com.stepwise.domain.fake.FakeCompositionRepository
import com.stepwise.domain.fake.FakeHabitRepository
import com.stepwise.domain.fake.FakeRecurrenceOccurrenceRepository
import com.stepwise.domain.fake.FakeRecurrenceRuleRepository
import com.stepwise.domain.fake.FakeSessionRepository
import com.stepwise.domain.fake.FakeTaskRepository
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import kotlin.time.Instant

/**
 * R-AC9's named strategy (`ARCHITECTURE.md` §608): "Existing non-routine actions and timer
 * continue unchanged." [StartTimerUseCase]/[StopTimerUseCase] take no `CompositionRepository` at
 * all (confirmed by their own constructors) - this is a regression guard proving that fact in a
 * running test, not re-deriving the DEV-026 Timer test suite, which this file does not duplicate.
 * The second case is ADR-025 decision 3's own claim in executable form: a standalone Activity's
 * Timer-written Session is the exact same row a Routine child placement for that Activity
 * resolves to, with no second fact and no re-write.
 */
class RoutineExistingExecutionRegressionTest {
    private val owner = UserId("owner")
    private val activityId = ActivityId("walking")
    private val today = LocalDate(2026, 12, 7)
    private val now = Instant.parse("2026-12-07T09:00:00Z")

    @Test
    fun `a standalone activity's timer starts and stops exactly as before composition existed`() =
        runTest {
            val sessions = FakeSessionRepository()
            val stopped = runTimerToCompletion(sessions)

            assertEquals(ExecutionStatus.DONE, stopped.status)
            val expectedId = SessionIdentity.deterministicId(ExecutableKind.ACTIVITY, activityId.value, today)
            assertEquals(expectedId, stopped.id)
        }

    @Test
    fun `a timer-completed activity session is the exact same fact a routine placement resolves to`() =
        runTest {
            val sessions = FakeSessionRepository()
            val stopped = runTimerToCompletion(sessions)

            val placement =
                CompositionPlacement(
                    "placement-walking",
                    ExecutableKind.ACTIVITY,
                    "walking",
                    null,
                    null,
                    today,
                    null,
                    null,
                )
            val revision = CompositionRevision(today, "Morning", listOf(placement))
            val routine = Composition("routine", CompositionKind.ROUTINE, listOf(revision))
            val compositions = FakeCompositionRepository(mapOf(owner to listOf(routine)))
            val recurrence = FakeRecurrenceRuleRepository()
            val occurrences = FakeRecurrenceOccurrenceRepository()
            val days = GetCompositionDayUseCase(compositions, ResolveOccurrencesUseCase(recurrence, occurrences))
            val outcomes = GetCompositionOutcomeUseCase(days, sessions, FakeClock(now))

            val day = days.execute(owner, "routine", today)
            check(day is AppResult.Success)
            val target = checkNotNull(day.value).scheduledChildren.single().target
            assertEquals(stopped.id, target.sessionId())

            val outcome = outcomes.execute(owner, "routine", today, TimeZone.UTC)
            check(outcome is AppResult.Success)
            assertEquals(CompositionOutcome.DONE, outcome.value)
        }

    private suspend fun runTimerToCompletion(sessions: FakeSessionRepository): Session {
        val activities = FakeActivityRepository()
        activities.seed(walkingActivity())
        val clock = FakeClock(now)
        val events = DomainEventBusImpl()
        val start = StartTimerUseCase(activities, sessions, FakeIdGenerator(), clock, events)
        val complete =
            CompleteOccurrenceUseCase(
                metricResolver = MetricResolver(FakeTaskRepository(), activities, FakeHabitRepository()),
                recurrenceRuleRepository = FakeRecurrenceRuleRepository(),
                recurrenceOccurrenceRepository = FakeRecurrenceOccurrenceRepository(),
                sessionRepository = sessions,
                taskRepository = FakeTaskRepository(),
                idGenerator = FakeIdGenerator(),
                clock = clock,
                domainEventBus = events,
            )
        val stop = StopTimerUseCase(sessions, complete, clock)

        val started = start.execute(owner, activityId, TimeZone.UTC)
        check(started is AppResult.Success)
        val stopped = stop.execute(StopTimerCommand(owner, started.value.id))
        check(stopped is AppResult.Success)
        return stopped.value
    }

    private fun walkingActivity(): Activity =
        Activity(
            id = activityId,
            userId = owner,
            lifeAreaId = null,
            title = "Walking",
            icon = null,
            archived = false,
            sync = SyncMetadata(now, 1, null),
        )
}
