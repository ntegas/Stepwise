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
    fun `personal history separates adjacent years and excludes untimed actions`() =
        runTest {
            seedSession("s1", "walk", LocalDate(2026, 12, 31), ExecutionStatus.DONE, DURATION_METRIC_ID to 30.0)
            seedSession("s2", "walk", LocalDate(2027, 1, 1), ExecutionStatus.PARTIAL, DURATION_METRIC_ID to 15.0)
            seedSession("s3", "walk", LocalDate(2027, 1, 2), ExecutionStatus.DONE, metric = null)
            val years = (useCase.byYear(USER) as AppResult.Success).value
            assertEquals(listOf(2027, 2026), years.map { it.year })
            assertEquals(listOf(15.0, 30.0), years.map { it.entries.single().totalMinutes })
            assertEquals(45.0, (useCase.execute(USER) as AppResult.Success).value.single().totalMinutes)
        }

    @Test
    fun `a single timed action contributes its own measured minutes`() =
        runTest {
            seedSession("s1", "walking", LocalDate(2026, 12, 1), ExecutionStatus.DONE, DURATION_METRIC_ID to 30.0)
            val result = (useCase.execute(USER) as AppResult.Success).value
            assertEquals(listOf(LifetimePracticeEntry("walking", 30.0)), result)
        }

    @Test
    fun `two sessions for the same source on different days sum without double-counting`() =
        runTest {
            seedSession("s1", "walking", LocalDate(2026, 12, 1), ExecutionStatus.DONE, DURATION_METRIC_ID to 30.0)
            seedSession("s2", "walking", LocalDate(2026, 12, 2), ExecutionStatus.DONE, DURATION_METRIC_ID to 45.0)
            val result = (useCase.execute(USER) as AppResult.Success).value
            assertEquals(listOf(LifetimePracticeEntry("walking", 75.0)), result)
        }

    @Test
    fun `an untimed Done action contributes nothing - never an invented fallback`() =
        runTest {
            seedSession("s1", "walking", LocalDate(2026, 12, 1), ExecutionStatus.DONE, metric = null)
            val result = (useCase.execute(USER) as AppResult.Success).value
            assertTrue(result.isEmpty())
        }

    @Test
    fun `a session carrying only an unrelated metric is excluded, not blended into hours`() =
        runTest {
            seedSession("s1", "walking", LocalDate(2026, 12, 1), ExecutionStatus.DONE, OTHER_METRIC_ID to 12.0)
            val result = (useCase.execute(USER) as AppResult.Success).value
            assertTrue(result.isEmpty())
        }

    @Test
    fun `a cancelled session's value is excluded`() =
        runTest {
            seedSession("s1", "walking", LocalDate(2026, 12, 1), ExecutionStatus.CANCELLED, DURATION_METRIC_ID to 30.0)
            val result = (useCase.execute(USER) as AppResult.Success).value
            assertTrue(result.isEmpty())
        }

    @Test
    fun `different sources never blend into one total`() =
        runTest {
            seedSession("s1", "walking", LocalDate(2026, 12, 1), ExecutionStatus.DONE, DURATION_METRIC_ID to 30.0)
            seedSession("s2", "reading", LocalDate(2026, 12, 1), ExecutionStatus.DONE, DURATION_METRIC_ID to 20.0)
            val result = (useCase.execute(USER) as AppResult.Success).value.associateBy { it.sourceId }
            assertEquals(30.0, result["walking"]?.totalMinutes)
            assertEquals(20.0, result["reading"]?.totalMinutes)
        }

    @Test
    fun `another user's sessions never contribute to this user's lifetime total`() =
        runTest {
            seedSession("s1", "walking", LocalDate(2026, 12, 1), ExecutionStatus.DONE, DURATION_METRIC_ID to 30.0)
            val otherUserSession =
                buildSession("s2", "walking", LocalDate(2026, 12, 1), ExecutionStatus.DONE).copy(userId = OTHER_USER)
            seedBuiltSession(otherUserSession, DURATION_METRIC_ID to 999.0)
            val result = (useCase.execute(USER) as AppResult.Success).value
            assertEquals(listOf(LifetimePracticeEntry("walking", 30.0)), result)
        }

    // FB-W10 logic/user-flow review (HIGH): a Habit's own metricId is freely user-chosen from
    // the same catalog - tracked by duration_minutes, it would otherwise leak into this
    // Activities-only aggregate with no Activity title to resolve against.
    @Test
    fun `a Habit timed with the same duration metric never leaks into this Activity-only total`() =
        runTest {
            val habitSession =
                buildSession("s1", "meditate", LocalDate(2026, 12, 1), ExecutionStatus.DONE)
                    .copy(sourceType = ExecutableKind.HABIT)
            seedBuiltSession(habitSession, DURATION_METRIC_ID to 10.0)
            val result = (useCase.execute(USER) as AppResult.Success).value
            assertTrue(result.isEmpty())
        }

    private suspend fun seedSession(
        sessionId: String,
        sourceId: String,
        date: LocalDate,
        status: ExecutionStatus,
        metric: Pair<MetricId, Double>?,
    ) {
        seedBuiltSession(buildSession(sessionId, sourceId, date, status), metric)
    }

    private fun buildSession(
        sessionId: String,
        sourceId: String,
        date: LocalDate,
        status: ExecutionStatus,
    ): Session =
        Session(
            id = SessionId(sessionId),
            userId = USER,
            sourceType = ExecutableKind.ACTIVITY,
            sourceId = sourceId,
            date = date,
            status = status,
            clientEventId = "client-$sessionId",
            notes = null,
            startedAt = null,
            pausedAt = null,
            sync = SyncMetadata(updatedAt = NOW, version = 1, deletedAt = null),
        )

    private suspend fun seedBuiltSession(
        session: Session,
        metric: Pair<MetricId, Double>?,
    ) {
        val metricValues =
            if (metric == null) {
                emptyList()
            } else {
                val (metricId, minutes) = metric
                listOf(
                    SessionMetricValue(
                        id = SessionMetricValueId("${session.id.value}-${metricId.value}"),
                        sessionId = session.id,
                        metricId = metricId,
                        plannedValue = null,
                        actualValue = minutes,
                        sync = session.sync,
                    ),
                )
            }
        sessionRepository.upsertSessionWithMetricValues(session, metricValues)
    }
}
