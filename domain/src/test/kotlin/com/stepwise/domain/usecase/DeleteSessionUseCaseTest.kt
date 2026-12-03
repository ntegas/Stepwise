package com.stepwise.domain.usecase

import com.stepwise.core.common.AppError
import com.stepwise.core.common.AppResult
import com.stepwise.core.common.DomainEvent
import com.stepwise.core.common.DomainEventBusImpl
import com.stepwise.core.common.FakeClock
import com.stepwise.core.model.ExecutableKind
import com.stepwise.core.model.ExecutionStatus
import com.stepwise.core.model.Session
import com.stepwise.core.model.SessionId
import com.stepwise.core.model.SyncMetadata
import com.stepwise.core.model.UserId
import com.stepwise.domain.fake.FakeSessionRepository
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDate
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import kotlin.time.Instant

private val NOW = Instant.fromEpochMilliseconds(1_000_000)
private val USER = UserId("user-1")
private val OTHER_USER = UserId("user-2")

class DeleteSessionUseCaseTest {
    private val sessionRepository = FakeSessionRepository()
    private val domainEventBus = DomainEventBusImpl()
    private val useCase = DeleteSessionUseCase(sessionRepository, FakeClock(NOW), domainEventBus)

    private suspend fun seedSession(): Session {
        val session =
            Session(
                id = SessionId("session-1"),
                userId = USER,
                sourceType = ExecutableKind.TASK,
                sourceId = "task-1",
                date = LocalDate(2026, 11, 14),
                status = ExecutionStatus.DONE,
                clientEventId = "event-1",
                notes = null,
                sync = SyncMetadata(updatedAt = NOW, version = 2, deletedAt = null),
            )
        sessionRepository.upsertSessionWithMetricValues(session, emptyList())
        return session
    }

    @Test
    fun `delete sets deletedAt rather than removing the row`() =
        runTest {
            seedSession()

            val result = useCase.execute(USER, SessionId("session-1"))

            check(result is AppResult.Success)
            val reloaded = sessionRepository.getById(SessionId("session-1"))
            check(reloaded is AppResult.Success)
            assertNotNull(reloaded.value)
            assertNotNull(reloaded.value?.sync?.deletedAt)
            assertEquals(1, sessionRepository.sessionCount)
        }

    @Test
    fun `delete preserves the Session's existing sync version unchanged`() =
        runTest {
            seedSession()

            useCase.execute(USER, SessionId("session-1"))

            val reloaded = sessionRepository.getById(SessionId("session-1"))
            check(reloaded is AppResult.Success)
            assertEquals(2, reloaded.value?.sync?.version)
        }

    @Test
    fun `deleting a session owned by a different user is rejected`() =
        runTest {
            seedSession()

            val result = useCase.execute(OTHER_USER, SessionId("session-1"))

            check(result is AppResult.Failure)
            assertTrue(result.error is AppError.Auth)
        }

    // DEV-028, AC6/AC8: the Widget and the App's own Today/History screens both react to this
    // event, mirroring the same assertion CompleteOccurrenceUseCaseTest/StartTimerUseCaseTest
    // already carry for their own write paths.
    @Test
    fun `a successful delete publishes DomainEvent DataChanged`() =
        runTest {
            seedSession()
            val received = mutableListOf<DomainEvent>()
            val collector = launch { domainEventBus.events.toList(received) }
            runCurrent()

            val result = useCase.execute(USER, SessionId("session-1"))
            // Re-runs the collector past execute()'s own publish() - see
            // CompleteOccurrenceUseCaseTest's matching test for why this second call is needed.
            runCurrent()

            check(result is AppResult.Success)
            assertEquals(listOf(DomainEvent.DataChanged("Session")), received)
            collector.cancel()
        }

    @Test
    fun `a rejected delete publishes nothing`() =
        runTest {
            seedSession()
            val received = mutableListOf<DomainEvent>()
            val collector = launch { domainEventBus.events.toList(received) }
            runCurrent()

            val result = useCase.execute(OTHER_USER, SessionId("session-1"))

            check(result is AppResult.Failure)
            assertEquals(emptyList<DomainEvent>(), received)
            collector.cancel()
        }
}
