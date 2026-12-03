package com.stepwise.domain.usecase

import com.stepwise.core.common.AppResult
import com.stepwise.core.common.DomainEventBusImpl
import com.stepwise.core.common.FakeClock
import com.stepwise.core.model.ExecutableKind
import com.stepwise.core.model.ExecutionStatus
import com.stepwise.core.model.Session
import com.stepwise.core.model.SessionId
import com.stepwise.core.model.SyncMetadata
import com.stepwise.core.model.UserId
import com.stepwise.domain.fake.FakeSessionRepository
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDate
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import kotlin.time.Instant

private val STARTED_AT = Instant.fromEpochMilliseconds(1_000_000)
private val NOW = Instant.fromEpochMilliseconds(2_000_000)
private val USER = UserId("user-1")
private val OTHER_USER = UserId("user-2")
private val SESSION_ID = SessionId("session-1")

class PauseTimerUseCaseTest {
    private val sessionRepository = FakeSessionRepository()
    private val clock = FakeClock(NOW)
    private val useCase = PauseTimerUseCase(sessionRepository, clock, DomainEventBusImpl())

    private fun runningSession(pausedAt: Instant? = null): Session =
        Session(
            id = SESSION_ID,
            userId = USER,
            sourceType = ExecutableKind.ACTIVITY,
            sourceId = "activity-1",
            date = LocalDate(2026, 11, 15),
            status = ExecutionStatus.IN_PROGRESS,
            clientEventId = "client-1",
            notes = null,
            startedAt = STARTED_AT,
            pausedAt = pausedAt,
            sync = SyncMetadata(updatedAt = STARTED_AT, version = 1, deletedAt = null),
        )

    @Test
    fun `pausing a running Timer freezes pausedAt at now`() =
        runTest {
            sessionRepository.upsertSessionWithMetricValues(runningSession(), emptyList())

            val result = useCase.execute(USER, SESSION_ID)

            assertEquals(NOW, (result as AppResult.Success).value.pausedAt)
        }

    @Test
    fun `pausing an already-paused Timer is idempotent and never overwrites the original pausedAt`() =
        runTest {
            val firstPause = Instant.fromEpochMilliseconds(1_500_000)
            sessionRepository.upsertSessionWithMetricValues(runningSession(pausedAt = firstPause), emptyList())

            val result = useCase.execute(USER, SESSION_ID)

            assertEquals(firstPause, (result as AppResult.Success).value.pausedAt)
        }

    @Test
    fun `pausing another user's Timer fails`() =
        runTest {
            sessionRepository.upsertSessionWithMetricValues(runningSession(), emptyList())

            val result = useCase.execute(OTHER_USER, SESSION_ID)

            assertTrue(result is AppResult.Failure)
        }

    @Test
    fun `pausing a Session that is not IN_PROGRESS fails`() =
        runTest {
            sessionRepository.upsertSessionWithMetricValues(
                runningSession().copy(status = ExecutionStatus.DONE),
                emptyList(),
            )

            val result = useCase.execute(USER, SESSION_ID)

            assertTrue(result is AppResult.Failure)
        }
}
