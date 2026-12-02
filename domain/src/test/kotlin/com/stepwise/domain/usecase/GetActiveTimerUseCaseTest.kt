package com.stepwise.domain.usecase

import com.stepwise.core.model.ActivityId
import com.stepwise.core.model.ExecutableKind
import com.stepwise.core.model.ExecutionStatus
import com.stepwise.core.model.Session
import com.stepwise.core.model.SessionId
import com.stepwise.core.model.SyncMetadata
import com.stepwise.core.model.UserId
import com.stepwise.domain.fake.FakeSessionRepository
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDate
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test
import kotlin.time.Instant

private val NOW = Instant.fromEpochMilliseconds(1_000_000)
private val USER = UserId("user-1")
private val OTHER_USER = UserId("user-2")
private val ACTIVITY_ID = ActivityId("activity-1")

private fun session(
    id: String,
    sourceId: String,
    userId: UserId = USER,
    status: ExecutionStatus = ExecutionStatus.IN_PROGRESS,
): Session =
    Session(
        id = SessionId(id),
        userId = userId,
        sourceType = ExecutableKind.ACTIVITY,
        sourceId = sourceId,
        date = LocalDate(2026, 11, 15),
        status = status,
        clientEventId = "client-$id",
        notes = null,
        startedAt = if (status == ExecutionStatus.IN_PROGRESS) NOW else null,
        sync = SyncMetadata(updatedAt = NOW, version = 1, deletedAt = null),
    )

class GetActiveTimerUseCaseTest {
    private val sessionRepository = FakeSessionRepository()
    private val useCase = GetActiveTimerUseCase(sessionRepository)

    @Test
    fun `no running Timer for this Activity returns null`() =
        runTest {
            val result = useCase.execute(USER, ACTIVITY_ID).first()

            assertNull(result)
        }

    @Test
    fun `an IN_PROGRESS Session for this Activity is surfaced as an ActiveTimer`() =
        runTest {
            sessionRepository.upsertSessionWithMetricValues(session("session-1", ACTIVITY_ID.value), emptyList())

            val result = useCase.execute(USER, ACTIVITY_ID).first()

            assertEquals(SessionId("session-1"), result?.sessionId)
            assertEquals(NOW, result?.startedAt)
        }

    @Test
    fun `a DONE Session for this Activity is not an active Timer`() =
        runTest {
            sessionRepository.upsertSessionWithMetricValues(
                session("session-1", ACTIVITY_ID.value, status = ExecutionStatus.DONE),
                emptyList(),
            )

            val result = useCase.execute(USER, ACTIVITY_ID).first()

            assertNull(result)
        }

    @Test
    fun `another user's running Timer for the same Activity id is never surfaced`() =
        runTest {
            sessionRepository.upsertSessionWithMetricValues(
                session("session-1", ACTIVITY_ID.value, userId = OTHER_USER),
                emptyList(),
            )

            val result = useCase.execute(USER, ACTIVITY_ID).first()

            assertNull(result)
        }

    @Test
    fun `with no activityId, the global read finds a running Timer across any Activity`() =
        runTest {
            sessionRepository.upsertSessionWithMetricValues(session("session-1", "activity-9"), emptyList())

            val result = useCase.execute(USER, activityId = null).first()

            assertEquals(SessionId("session-1"), result?.sessionId)
        }
}
