package com.stepwise.domain.usecase

import com.stepwise.core.common.AppResult
import com.stepwise.core.common.DomainEvent
import com.stepwise.core.common.DomainEventBusImpl
import com.stepwise.core.common.FakeClock
import com.stepwise.core.common.FakeIdGenerator
import com.stepwise.core.model.Activity
import com.stepwise.core.model.ActivityId
import com.stepwise.core.model.ExecutableKind
import com.stepwise.core.model.ExecutionStatus
import com.stepwise.core.model.Session
import com.stepwise.core.model.SessionIdentity
import com.stepwise.core.model.SyncMetadata
import com.stepwise.core.model.UserId
import com.stepwise.domain.fake.FakeActivityRepository
import com.stepwise.domain.fake.FakeSessionRepository
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

private val TODAY = LocalDate(2026, 11, 15)

// NOW must land on TODAY's own calendar date in UTC - clock.todayIn(UTC) is what
// StartTimerUseCase actually computes "today" from (same gap GetTodayAgendaUseCaseTest's own
// NOW/TODAY comment warns about).
private val NOW = LocalDateTime(2026, 11, 15, 12, 0).toInstant(TimeZone.UTC)
private val LATER = LocalDateTime(2026, 11, 15, 13, 0).toInstant(TimeZone.UTC)
private val USER = UserId("user-1")
private val OTHER_USER = UserId("user-2")
private val ACTIVITY_ID = ActivityId("activity-1")

class StartTimerUseCaseTest {
    private val activityRepository = FakeActivityRepository()
    private val sessionRepository = FakeSessionRepository()
    private val clock = FakeClock(NOW)
    private val domainEventBus = DomainEventBusImpl()
    private val useCase =
        StartTimerUseCase(activityRepository, sessionRepository, FakeIdGenerator(), clock, domainEventBus)

    private fun seedActivity(userId: UserId = USER) {
        activityRepository.seed(
            Activity(
                id = ACTIVITY_ID,
                userId = userId,
                lifeAreaId = null,
                title = "Running",
                icon = null,
                archived = false,
                sync = SyncMetadata(updatedAt = NOW, version = 1, deletedAt = null),
            ),
        )
    }

    @Test
    fun `starting a Timer writes an IN_PROGRESS Session with startedAt = now`() =
        runTest {
            seedActivity()

            val result = useCase.execute(USER, ACTIVITY_ID, TimeZone.UTC)

            val session = (result as AppResult.Success).value
            assertEquals(ExecutionStatus.IN_PROGRESS, session.status)
            assertEquals(NOW, session.startedAt)
            assertEquals(null, session.pausedAt)
            assertEquals(1, sessionRepository.sessionCount)
        }

    // DEV-028, AC6/AC8: WidgetRefreshCoordinator (:feature:widget) and the App's own Today/
    // Activity screens both react to this event, so a Timer started from either surface shows
    // up on the other.
    @Test
    fun `starting a Timer publishes DomainEvent DataChanged`() =
        runTest {
            seedActivity()
            val received = mutableListOf<DomainEvent>()
            val collector = launch { domainEventBus.events.toList(received) }
            runCurrent()

            val result = useCase.execute(USER, ACTIVITY_ID, TimeZone.UTC)
            // Re-runs the collector past execute()'s own publish() - see
            // CompleteOccurrenceUseCaseTest's matching test for why this second call is needed.
            runCurrent()

            check(result is AppResult.Success)
            assertEquals(listOf(DomainEvent.DataChanged("ActiveTimer")), received)
            collector.cancel()
        }

    @Test
    fun `starting a Timer twice is idempotent and never resets an already-running startedAt`() =
        runTest {
            seedActivity()
            useCase.execute(USER, ACTIVITY_ID, TimeZone.UTC)
            clock.advanceTo(LATER)

            val result = useCase.execute(USER, ACTIVITY_ID, TimeZone.UTC)

            val session = (result as AppResult.Success).value
            assertEquals(NOW, session.startedAt) // not LATER - a double-tap must not discard elapsed time
            assertEquals(1, sessionRepository.sessionCount)
        }

    @Test
    fun `starting a Timer for an Activity owned by another user fails`() =
        runTest {
            seedActivity(userId = OTHER_USER)

            val result = useCase.execute(USER, ACTIVITY_ID, TimeZone.UTC)

            assertTrue(result is AppResult.Failure)
        }

    @Test
    fun `starting a Timer revives a same-day Session the user had previously deleted`() =
        runTest {
            seedActivity()
            val sessionId = SessionIdentity.deterministicId(ExecutableKind.ACTIVITY, ACTIVITY_ID.value, TODAY)
            sessionRepository.upsertSessionWithMetricValues(
                Session(
                    id = sessionId,
                    userId = USER,
                    sourceType = ExecutableKind.ACTIVITY,
                    sourceId = ACTIVITY_ID.value,
                    date = TODAY,
                    status = ExecutionStatus.CANCELLED,
                    clientEventId = "client-1",
                    notes = null,
                    sync = SyncMetadata(updatedAt = NOW, version = 2, deletedAt = NOW),
                ),
                emptyList(),
            )

            val result = useCase.execute(USER, ACTIVITY_ID, TimeZone.UTC)

            val session = (result as AppResult.Success).value
            assertFalse(session.sync.isDeleted)
            assertEquals(ExecutionStatus.IN_PROGRESS, session.status)
            assertEquals("client-1", session.clientEventId) // preserved, not regenerated
        }

    @Test
    fun `starting a Timer never overwrites an already-completed same-day Session`() =
        runTest {
            // DEV-026 review regression (CRITICAL, logic + user-flow reviewers): the first draft
            // only special-cased an existing IN_PROGRESS row, so a live DONE/PARTIAL/etc Session
            // (e.g. from Manual Entry) silently flipped back to IN_PROGRESS, discarding its
            // status - and then CancelTimerUseCase's own IN_PROGRESS-only guard was trivially
            // satisfied, letting Start-then-Cancel tombstone an already-completed Session.
            seedActivity()
            val sessionId = SessionIdentity.deterministicId(ExecutableKind.ACTIVITY, ACTIVITY_ID.value, TODAY)
            sessionRepository.upsertSessionWithMetricValues(
                Session(
                    id = sessionId,
                    userId = USER,
                    sourceType = ExecutableKind.ACTIVITY,
                    sourceId = ACTIVITY_ID.value,
                    date = TODAY,
                    status = ExecutionStatus.DONE,
                    clientEventId = "client-1",
                    notes = null,
                    sync = SyncMetadata(updatedAt = NOW, version = 2, deletedAt = null),
                ),
                emptyList(),
            )

            val result = useCase.execute(USER, ACTIVITY_ID, TimeZone.UTC)

            assertTrue(result is AppResult.Failure)
            val stored = requireNotNull((sessionRepository.getById(sessionId) as AppResult.Success).value)
            assertEquals(ExecutionStatus.DONE, stored.status) // untouched, not silently flipped
        }

    @Test
    fun `starting a Timer resumes one already running from a previous day, not a second one`() =
        runTest {
            // DEV-026 review regression (HIGH, logic reviewer): ARCHITECTURE.md §19.8's own
            // invariant ("if an in-progress Session already exists for that Activity, it's
            // resumed... rather than a second one created") has no "today" qualifier, but the
            // first draft only ever checked today's own deterministic id.
            seedActivity()
            val yesterday = LocalDate(2026, 11, 14)
            val yesterdaySessionId =
                SessionIdentity.deterministicId(ExecutableKind.ACTIVITY, ACTIVITY_ID.value, yesterday)
            sessionRepository.upsertSessionWithMetricValues(
                Session(
                    id = yesterdaySessionId,
                    userId = USER,
                    sourceType = ExecutableKind.ACTIVITY,
                    sourceId = ACTIVITY_ID.value,
                    date = yesterday,
                    status = ExecutionStatus.IN_PROGRESS,
                    clientEventId = "client-1",
                    notes = null,
                    startedAt = NOW,
                    sync = SyncMetadata(updatedAt = NOW, version = 1, deletedAt = null),
                ),
                emptyList(),
            )

            val result = useCase.execute(USER, ACTIVITY_ID, TimeZone.UTC)

            val session = (result as AppResult.Success).value
            assertEquals(yesterdaySessionId, session.id) // the leftover run, not a fresh today's row
            assertEquals(1, sessionRepository.sessionCount)
        }
}
