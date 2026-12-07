package com.stepwise.domain.usecase

import com.stepwise.core.common.AppResult
import com.stepwise.core.model.ExecutableKind
import com.stepwise.core.model.ExecutionStatus
import com.stepwise.core.model.Metric
import com.stepwise.core.model.MetricId
import com.stepwise.core.model.Session
import com.stepwise.core.model.SessionId
import com.stepwise.core.model.SessionMetricValue
import com.stepwise.core.model.SessionMetricValueId
import com.stepwise.core.model.SyncMetadata
import com.stepwise.core.model.UserId
import com.stepwise.domain.fake.FakeMetricRepository
import com.stepwise.domain.fake.FakeSessionRepository
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDate
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import kotlin.time.Instant

private val NOW = Instant.fromEpochMilliseconds(0)
private val USER = UserId("user-1")
private val OTHER_USER = UserId("user-2")
private val DURATION_METRIC_ID = MetricId("duration_minutes")
private val OTHER_METRIC_ID = MetricId("reps_count")

/** ARCHITECTURE.md's own named test strategy for P10 ("duration provenance and no double-count"). */
class LifetimeDurationTest {
    private val sessionRepository = FakeSessionRepository()
    private val metricRepository = FakeMetricRepository()
    private val useCase = GetLifetimePracticeHoursUseCase(sessionRepository, GetMetricsUseCase(metricRepository))

    init {
        metricRepository.seed(Metric(DURATION_METRIC_ID, "duration_minutes", "minutes"))
        metricRepository.seed(Metric(OTHER_METRIC_ID, "reps_count", "count"))
    }

    @Test
    fun `a single timed action contributes its own measured minutes`() =
        runTest {
            seedSession("s1", "walking", LocalDate(2026, 12, 1), ExecutionStatus.DONE, DURATION_METRIC_ID, 30.0)
            val result = (useCase.execute(USER) as AppResult.Success).value
            assertEquals(listOf(LifetimePracticeEntry("walking", 30.0)), result)
        }

    @Test
    fun `two sessions for the same source on different days sum without double-counting`() =
        runTest {
            seedSession("s1", "walking", LocalDate(2026, 12, 1), ExecutionStatus.DONE, DURATION_METRIC_ID, 30.0)
            seedSession("s2", "walking", LocalDate(2026, 12, 2), ExecutionStatus.DONE, DURATION_METRIC_ID, 45.0)
            val result = (useCase.execute(USER) as AppResult.Success).value
            assertEquals(listOf(LifetimePracticeEntry("walking", 75.0)), result)
        }

    @Test
    fun `an untimed Done action contributes nothing - never an invented fallback`() =
        runTest {
            seedSession("s1", "walking", LocalDate(2026, 12, 1), ExecutionStatus.DONE, metricId = null, minutes = null)
            val result = (useCase.execute(USER) as AppResult.Success).value
            assertTrue(result.isEmpty())
        }

    @Test
    fun `a session carrying only an unrelated metric is excluded, not blended into hours`() =
        runTest {
            seedSession("s1", "walking", LocalDate(2026, 12, 1), ExecutionStatus.DONE, OTHER_METRIC_ID, 12.0)
            val result = (useCase.execute(USER) as AppResult.Success).value
            assertTrue(result.isEmpty())
        }

    @Test
    fun `a cancelled session's value is excluded`() =
        runTest {
            seedSession("s1", "walking", LocalDate(2026, 12, 1), ExecutionStatus.CANCELLED, DURATION_METRIC_ID, 30.0)
            val result = (useCase.execute(USER) as AppResult.Success).value
            assertTrue(result.isEmpty())
        }

    @Test
    fun `different sources never blend into one total`() =
        runTest {
            seedSession("s1", "walking", LocalDate(2026, 12, 1), ExecutionStatus.DONE, DURATION_METRIC_ID, 30.0)
            seedSession("s2", "reading", LocalDate(2026, 12, 1), ExecutionStatus.DONE, DURATION_METRIC_ID, 20.0)
            val result = (useCase.execute(USER) as AppResult.Success).value.associateBy { it.sourceId }
            assertEquals(30.0, result["walking"]?.totalMinutes)
            assertEquals(20.0, result["reading"]?.totalMinutes)
        }

    @Test
    fun `another user's sessions never contribute to this user's lifetime total`() =
        runTest {
            seedSession("s1", "walking", LocalDate(2026, 12, 1), ExecutionStatus.DONE, DURATION_METRIC_ID, 30.0)
            seedSession(
                "s2",
                "walking",
                LocalDate(2026, 12, 1),
                ExecutionStatus.DONE,
                DURATION_METRIC_ID,
                999.0,
                userId = OTHER_USER,
            )
            val result = (useCase.execute(USER) as AppResult.Success).value
            assertEquals(listOf(LifetimePracticeEntry("walking", 30.0)), result)
        }

    // FB-W10 logic/user-flow review (HIGH): a Habit's own metricId is freely user-chosen from
    // the same catalog - tracked by duration_minutes, it would otherwise leak into this
    // Activities-only aggregate with no Activity title to resolve against.
    @Test
    fun `a Habit timed with the same duration metric never leaks into this Activity-only total`() =
        runTest {
            seedSession(
                "s1",
                "meditate",
                LocalDate(2026, 12, 1),
                ExecutionStatus.DONE,
                DURATION_METRIC_ID,
                10.0,
                sourceType = ExecutableKind.HABIT,
            )
            val result = (useCase.execute(USER) as AppResult.Success).value
            assertTrue(result.isEmpty())
        }

    private suspend fun seedSession(
        sessionId: String,
        sourceId: String,
        date: LocalDate,
        status: ExecutionStatus,
        metricId: MetricId?,
        minutes: Double?,
        userId: UserId = USER,
        sourceType: ExecutableKind = ExecutableKind.ACTIVITY,
    ) {
        val sync = SyncMetadata(updatedAt = NOW, version = 1, deletedAt = null)
        val session =
            Session(
                id = SessionId(sessionId),
                userId = userId,
                sourceType = sourceType,
                sourceId = sourceId,
                date = date,
                status = status,
                clientEventId = "client-$sessionId",
                notes = null,
                startedAt = null,
                pausedAt = null,
                sync = sync,
            )
        val metricValues =
            if (metricId == null || minutes == null) {
                emptyList()
            } else {
                listOf(
                    SessionMetricValue(
                        id = SessionMetricValueId("$sessionId-${metricId.value}"),
                        sessionId = session.id,
                        metricId = metricId,
                        plannedValue = null,
                        actualValue = minutes,
                        sync = sync,
                    ),
                )
            }
        sessionRepository.upsertSessionWithMetricValues(session, metricValues)
    }
}
