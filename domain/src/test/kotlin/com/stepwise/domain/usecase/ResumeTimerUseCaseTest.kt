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
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import kotlin.time.Instant

private val STARTED_AT = Instant.fromEpochMilliseconds(1_000_000)
private val PAUSED_AT = Instant.fromEpochMilliseconds(1_500_000)
private val NOW = Instant.fromEpochMilliseconds(2_000_000) // 500_000ms after PAUSED_AT
private val USER = UserId("user-1")
private val OTHER_USER = UserId("user-2")
private val SESSION_ID = SessionId("session-1")

class ResumeTimerUseCaseTest {
    private val sessionRepository = FakeSessionRepository()
    private val clock = FakeClock(NOW)
    private val useCase = ResumeTimerUseCase(sessionRepository, clock, DomainEventBusImpl())

    private fun pausedSession(): Session =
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
            pausedAt = PAUSED_AT,
            sync = SyncMetadata(updatedAt = PAUSED_AT, version = 1, deletedAt = null),
        )

    @Test
    fun `resuming shifts startedAt forward by the paused duration and clears pausedAt`() =
        runTest {
            // ADR-018's own worked example: paused for 500_000ms, so elapsed-at-resume
            // (now - shiftedStartedAt) must equal elapsed-at-pause (PAUSED_AT - STARTED_AT),
            // i.e. the paused interval contributes zero elapsed time.
            sessionRepository.upsertSessionWithMetricValues(pausedSession(), emptyList())

            val result = useCase.execute(USER, SESSION_ID)

            val session = (result as AppResult.Success).value
            assertNull(session.pausedAt)
            val elapsedAtPause = PAUSED_AT - STARTED_AT
            val elapsedAfterResume = NOW - requireNotNull(session.startedAt)
            assertEquals(elapsedAtPause, elapsedAfterResume)
        }

    @Test
    fun `resuming after a clock rollback below startedAt leaves startedAt untouched`() =
        runTest {
            // DEV-031 review fix (adversarial reviewer, HIGH): a pausedAt before startedAt only
            // happens when the device clock jumped backward between Start and Pause, so the
            // recorded Pause instant isn't trustworthy. Anchoring the shift at `now` here (the
            // pre-fix behavior) would discard every second already elapsed since startedAt -
            // leaving startedAt unchanged instead makes the untrustworthy Pause a no-op, matching
            // what an unpaused Timer already does when the same clock glitch self-corrects.
            val beforeStart = Instant.fromEpochMilliseconds(0)
            sessionRepository.upsertSessionWithMetricValues(pausedSession().copy(pausedAt = beforeStart), emptyList())
            val resumed = (useCase.execute(USER, SESSION_ID) as AppResult.Success).value
            assertEquals(STARTED_AT, resumed.startedAt)
            assertNull(resumed.pausedAt)
        }

    @Test
    fun `a clock rollback during Pause reports the same elapsed time as never pausing at all`() =
        runTest {
            // DEV-031 review fix (adversarial reviewer, HIGH): Path A (never pauses through a
            // backward-then-forward clock glitch) and Path B (pauses mid-glitch, then resumes
            // once the clock has self-corrected) must report the same elapsed time for the same
            // real Start/Stop instants - the pre-fix formula silently zeroed out everything
            // elapsed before a Pause tapped during the glitch, making Path B report far less.
            val beforeStart = Instant.fromEpochMilliseconds(0) // the backward-glitch Pause reading
            sessionRepository.upsertSessionWithMetricValues(pausedSession().copy(pausedAt = beforeStart), emptyList())

            val resumed = (useCase.execute(USER, SESSION_ID) as AppResult.Success).value

            val laterStop = NOW + kotlin.time.Duration.parse("PT100S")
            val pathBElapsed = laterStop - requireNotNull(resumed.startedAt)
            val pathAElapsed = laterStop - STARTED_AT // never paused: elapsed is just stop - start
            assertEquals(pathAElapsed, pathBElapsed)
        }

    @Test
    fun `resuming a Timer that is not paused is a no-op`() =
        runTest {
            sessionRepository.upsertSessionWithMetricValues(pausedSession().copy(pausedAt = null), emptyList())

            val result = useCase.execute(USER, SESSION_ID)

            val session = (result as AppResult.Success).value
            assertEquals(STARTED_AT, session.startedAt)
            assertEquals(1, sessionRepository.upsertCallCount) // only the seed write above - a true no-op
        }

    @Test
    fun `resuming another user's Timer fails`() =
        runTest {
            // DEV-026 review regression (security reviewer, MEDIUM): every sibling Timer Use
            // Case has this test; Resume/Stop were missing it even though their own ownership
            // check code was already correct.
            sessionRepository.upsertSessionWithMetricValues(pausedSession(), emptyList())

            val result = useCase.execute(OTHER_USER, SESSION_ID)

            assertTrue(result is AppResult.Failure)
        }

    @Test
    fun `resuming a Session that is not IN_PROGRESS fails`() =
        runTest {
            sessionRepository.upsertSessionWithMetricValues(
                pausedSession().copy(status = ExecutionStatus.DONE),
                emptyList(),
            )

            val result = useCase.execute(USER, SESSION_ID)

            assertTrue(result is AppResult.Failure)
        }
}
