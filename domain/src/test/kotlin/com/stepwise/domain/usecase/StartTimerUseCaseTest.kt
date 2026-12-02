package com.stepwise.domain.usecase

import com.stepwise.core.common.AppResult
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
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import kotlin.time.Instant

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
    private val useCase = StartTimerUseCase(activityRepository, sessionRepository, FakeIdGenerator(), clock)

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
}
