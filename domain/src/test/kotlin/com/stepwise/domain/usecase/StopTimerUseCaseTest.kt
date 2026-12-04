package com.stepwise.domain.usecase

import com.stepwise.core.common.AppResult
import com.stepwise.core.common.DomainEventBusImpl
import com.stepwise.core.common.FakeClock
import com.stepwise.core.common.FakeIdGenerator
import com.stepwise.core.model.Activity
import com.stepwise.core.model.ActivityId
import com.stepwise.core.model.ExecutableKind
import com.stepwise.core.model.ExecutionStatus
import com.stepwise.core.model.MetricId
import com.stepwise.core.model.Session
import com.stepwise.core.model.SessionIdentity
import com.stepwise.core.model.SyncMetadata
import com.stepwise.core.model.UserId
import com.stepwise.domain.fake.FakeActivityRepository
import com.stepwise.domain.fake.FakeHabitRepository
import com.stepwise.domain.fake.FakeRecurrenceOccurrenceRepository
import com.stepwise.domain.fake.FakeRecurrenceRuleRepository
import com.stepwise.domain.fake.FakeSessionRepository
import com.stepwise.domain.fake.FakeTaskRepository
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDate
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import kotlin.time.Instant

private val STARTED_AT = Instant.fromEpochMilliseconds(0)
private val NOW = Instant.fromEpochMilliseconds(90 * 60 * 1000L) // 90 minutes after STARTED_AT
private val USER = UserId("user-1")
private val OTHER_USER = UserId("user-2")
private val DATE = LocalDate(2026, 11, 15)

// The real id StartTimerUseCase/CompleteOccurrenceUseCase both compute for this (sourceType,
// sourceId, date) - not an arbitrary string, so StopTimerUseCase's finalization actually lands
// on the same row this test seeds, the exact thing "same deterministic row" below asserts.
private val SESSION_ID = SessionIdentity.deterministicId(ExecutableKind.ACTIVITY, "activity-1", DATE)
private val DURATION_METRIC = MetricId("duration_minutes")

class StopTimerUseCaseTest {
    private val taskRepository = FakeTaskRepository()
    private val activityRepository = FakeActivityRepository()
    private val habitRepository = FakeHabitRepository()
    private val sessionRepository = FakeSessionRepository()
    private val clock = FakeClock(NOW)
    private val completeOccurrenceUseCase =
        CompleteOccurrenceUseCase(
            metricResolver = MetricResolver(taskRepository, activityRepository, habitRepository),
            recurrenceRuleRepository = FakeRecurrenceRuleRepository(),
            recurrenceOccurrenceRepository = FakeRecurrenceOccurrenceRepository(),
            sessionRepository = sessionRepository,
            taskRepository = taskRepository,
            idGenerator = FakeIdGenerator(),
            clock = clock,
            domainEventBus = DomainEventBusImpl(),
        )
    private val useCase = StopTimerUseCase(sessionRepository, completeOccurrenceUseCase, clock)

    private suspend fun seedRunningSession(pausedAt: Instant? = null) {
        activityRepository.seed(
            Activity(
                id = ActivityId("activity-1"),
                userId = USER,
                lifeAreaId = null,
                title = "Running",
                icon = null,
                archived = false,
                sync = SyncMetadata(updatedAt = STARTED_AT, version = 1, deletedAt = null),
            ),
        )
        sessionRepository.upsertSessionWithMetricValues(
            Session(
                id = SESSION_ID,
                userId = USER,
                sourceType = ExecutableKind.ACTIVITY,
                sourceId = "activity-1",
                date = DATE,
                status = ExecutionStatus.IN_PROGRESS,
                clientEventId = "client-1",
                notes = null,
                startedAt = STARTED_AT,
                pausedAt = pausedAt,
                sync = SyncMetadata(updatedAt = STARTED_AT, version = 1, deletedAt = null),
            ),
            emptyList(),
        )
    }

    private fun stopCommand() =
        StopTimerCommand(userId = USER, sessionId = SESSION_ID, durationMetricId = DURATION_METRIC)

    @Test
    fun `saving after the clock moves before start never records negative minutes`() =
        runTest {
            seedRunningSession()
            clock.advanceTo(Instant.fromEpochMilliseconds(-1))
            val saved = (useCase.execute(stopCommand()) as AppResult.Success).value
            val values = (sessionRepository.getMetricValuesForSession(saved.id) as AppResult.Success).value
            assertEquals(0.0, values.single().actualValue)
        }

    @Test
    fun `stopping a Timer finalizes the same Session via CompleteOccurrenceUseCase, clearing startedAt`() =
        runTest {
            seedRunningSession()

            val result = useCase.execute(stopCommand())

            val session = (result as AppResult.Success).value
            assertEquals(SESSION_ID, session.id) // same deterministic row Start/Pause/Resume wrote
            assertEquals(ExecutionStatus.DONE, session.status)
            assertNull(session.startedAt) // CompleteOccurrenceUseCase's reconstruction omits it
            assertNull(session.pausedAt)
            assertEquals(1, sessionRepository.sessionCount) // never a second Session for this run
        }

    @Test
    fun `stopping a Timer logs the elapsed duration in minutes against durationMetricId`() =
        runTest {
            seedRunningSession()

            val result = useCase.execute(stopCommand())

            val session = (result as AppResult.Success).value
            val metricValue =
                (sessionRepository.getMetricValuesForSession(session.id) as AppResult.Success).value.single()
            assertEquals(DURATION_METRIC, metricValue.metricId)
            assertEquals(90.0, metricValue.actualValue) // 90 minutes elapsed, per NOW - STARTED_AT
        }

    @Test
    fun `stopping a paused Timer uses the elapsed time frozen at pause, not time since then`() =
        runTest {
            val pausedAt = Instant.fromEpochMilliseconds(30 * 60 * 1000L) // paused after 30 real minutes
            seedRunningSession(pausedAt = pausedAt)

            val result = useCase.execute(stopCommand())

            val session = (result as AppResult.Success).value
            val metricValue =
                (sessionRepository.getMetricValuesForSession(session.id) as AppResult.Success).value.single()
            assertEquals(30.0, metricValue.actualValue) // not 90 - frozen at pause, not at Save time
        }

    @Test
    fun `an explicit metric override for the same metric wins over the computed elapsed value`() =
        runTest {
            seedRunningSession()

            val result =
                useCase.execute(
                    StopTimerCommand(
                        userId = USER,
                        sessionId = SESSION_ID,
                        durationMetricId = DURATION_METRIC,
                        metricValues = listOf(MetricEntry(DURATION_METRIC, plannedValue = null, actualValue = 45.0)),
                    ),
                )

            val session = (result as AppResult.Success).value
            val metricValue =
                (sessionRepository.getMetricValuesForSession(session.id) as AppResult.Success).value.single()
            assertEquals(45.0, metricValue.actualValue) // the user's own correction, not the computed 90.0
        }

    @Test
    fun `stopping another user's Timer fails`() =
        runTest {
            // DEV-026 review regression (security reviewer, MEDIUM): every sibling Timer Use
            // Case has this test; Resume/Stop were missing it even though their own ownership
            // check code was already correct.
            seedRunningSession()

            val result =
                useCase.execute(
                    StopTimerCommand(userId = OTHER_USER, sessionId = SESSION_ID, durationMetricId = DURATION_METRIC),
                )

            assertTrue(result is AppResult.Failure)
        }

    @Test
    fun `stopping a Session that is not IN_PROGRESS fails`() =
        runTest {
            seedRunningSession()
            sessionRepository.upsertSessionWithMetricValues(
                requireNotNull((sessionRepository.getById(SESSION_ID) as AppResult.Success).value)
                    .copy(status = ExecutionStatus.DONE),
                emptyList(),
            )

            val result = useCase.execute(StopTimerCommand(userId = USER, sessionId = SESSION_ID))

            assertTrue(result is AppResult.Failure)
        }

    @Test
    fun `retrying Stop on an already-finalized Session returns it as success, not an error`() =
        runTest {
            // DEV-026 review regression (logic reviewer, MEDIUM): a client retry after a dropped
            // response (first Stop succeeded, the reply never reached the client) must not surface
            // "Timer is not running" for a Save that, in fact, already went through.
            seedRunningSession()
            val first = useCase.execute(stopCommand())
            val finalized = (first as AppResult.Success).value

            val retry = useCase.execute(stopCommand())

            val session = (retry as AppResult.Success).value
            assertEquals(finalized.id, session.id)
            assertEquals(ExecutionStatus.DONE, session.status)
            assertEquals(1, sessionRepository.sessionCount) // still the one row - no re-finalization
        }
}
