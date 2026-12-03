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
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import kotlin.time.Instant

private val NOW = Instant.fromEpochMilliseconds(1_000_000)
private val USER = UserId("user-1")
private val OTHER_USER = UserId("user-2")
private val SESSION_ID = SessionId("session-1")

class CancelTimerUseCaseTest {
    private val sessionRepository = FakeSessionRepository()
    private val useCase =
        CancelTimerUseCase(
            sessionRepository,
            DeleteSessionUseCase(sessionRepository, FakeClock(NOW), DomainEventBusImpl()),
        )

    private suspend fun seedSession(status: ExecutionStatus): Session {
        val session =
            Session(
                id = SESSION_ID,
                userId = USER,
                sourceType = ExecutableKind.ACTIVITY,
                sourceId = "activity-1",
                date = LocalDate(2026, 11, 15),
                status = status,
                clientEventId = "client-1",
                notes = null,
                startedAt = if (status == ExecutionStatus.IN_PROGRESS) NOW else null,
                sync = SyncMetadata(updatedAt = NOW, version = 1, deletedAt = null),
            )
        sessionRepository.upsertSessionWithMetricValues(session, emptyList())
        return session
    }

    @Test
    fun `cancelling a running Timer tombstones the Session, creating no completed row`() =
        runTest {
            seedSession(ExecutionStatus.IN_PROGRESS)

            val result = useCase.execute(USER, SESSION_ID)

            assertTrue(result is AppResult.Success)
            val stored = requireNotNull((sessionRepository.getById(SESSION_ID) as AppResult.Success).value)
            assertTrue(stored.sync.isDeleted)
            assertEquals(1, sessionRepository.sessionCount) // tombstoned, not a second row
        }

    @Test
    fun `cancelling a Session that is not IN_PROGRESS fails, never discarding a completed Session`() =
        runTest {
            seedSession(ExecutionStatus.DONE)

            val result = useCase.execute(USER, SESSION_ID)

            assertTrue(result is AppResult.Failure)
            val stored = requireNotNull((sessionRepository.getById(SESSION_ID) as AppResult.Success).value)
            assertFalse(stored.sync.isDeleted) // the guard - DONE must survive untouched
        }

    @Test
    fun `cancelling another user's Timer fails`() =
        runTest {
            seedSession(ExecutionStatus.IN_PROGRESS)

            val result = useCase.execute(OTHER_USER, SESSION_ID)

            assertTrue(result is AppResult.Failure)
        }
}
