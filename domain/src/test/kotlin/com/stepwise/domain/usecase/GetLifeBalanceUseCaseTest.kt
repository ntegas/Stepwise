package com.stepwise.domain.usecase

import com.stepwise.core.calculation.PeriodRange
import com.stepwise.core.common.AppResult
import com.stepwise.core.model.Activity
import com.stepwise.core.model.ActivityId
import com.stepwise.core.model.ExecutableKind
import com.stepwise.core.model.ExecutionStatus
import com.stepwise.core.model.Habit
import com.stepwise.core.model.HabitId
import com.stepwise.core.model.LifeArea
import com.stepwise.core.model.LifeAreaId
import com.stepwise.core.model.Metric
import com.stepwise.core.model.MetricId
import com.stepwise.core.model.Session
import com.stepwise.core.model.SessionId
import com.stepwise.core.model.SessionMetricValue
import com.stepwise.core.model.SessionMetricValueId
import com.stepwise.core.model.SyncMetadata
import com.stepwise.core.model.UserId
import com.stepwise.domain.fake.FakeActivityRepository
import com.stepwise.domain.fake.FakeHabitRepository
import com.stepwise.domain.fake.FakeLifeAreaRepository
import com.stepwise.domain.fake.FakeMetricRepository
import com.stepwise.domain.fake.FakeSessionRepository
import com.stepwise.domain.fake.FakeTaskRepository
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDate
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test
import kotlin.time.Instant

private val NOW = Instant.fromEpochMilliseconds(1_000_000)
private val USER = UserId("user-1")
private val SYNC = SyncMetadata(updatedAt = NOW, version = 1, deletedAt = null)
private val DURATION_METRIC_ID = MetricId("duration_minutes")
private val DISTANCE_METRIC_ID = MetricId("distance_km")

// A Tuesday, so this week is 2026-11-17..2026-11-23 and last week is 2026-11-10..2026-11-16.
private val THIS_WEEK_DATE = LocalDate(2026, 11, 17)
private val LAST_WEEK_DATE = LocalDate(2026, 11, 10)
private val PERIOD = PeriodRange.week(THIS_WEEK_DATE)

private fun lifeArea(
    id: String,
    archived: Boolean = false,
): LifeArea =
    LifeArea(
        id = LifeAreaId(id),
        userId = USER,
        name = id,
        icon = null,
        category = null,
        sortOrder = 0,
        archived = archived,
        sync = SYNC,
    )

private fun activity(
    id: String,
    lifeAreaId: LifeAreaId?,
): Activity =
    Activity(
        id = ActivityId(id),
        userId = USER,
        lifeAreaId = lifeAreaId,
        title = id,
        icon = null,
        archived = false,
        sync = SYNC,
    )

private fun seedDurationMetric(metricRepository: FakeMetricRepository) {
    metricRepository.seed(Metric(id = DURATION_METRIC_ID, key = "duration_minutes", canonicalUnit = "min"))
}

class GetLifeBalanceUseCaseTest {
    private val sessionRepository = FakeSessionRepository()
    private val activityRepository = FakeActivityRepository()
    private val habitRepository = FakeHabitRepository()
    private val taskRepository = FakeTaskRepository()
    private val lifeAreaRepository = FakeLifeAreaRepository()
    private val metricRepository = FakeMetricRepository()
    private val useCase =
        GetLifeBalanceUseCase(
            sessionRepository,
            activityRepository,
            habitRepository,
            taskRepository,
            lifeAreaRepository,
            metricRepository,
        )

    private var nextSessionSuffix = 0

    private suspend fun seedSession(
        source: Pair<ExecutableKind, String>,
        date: LocalDate,
        metricId: MetricId? = DURATION_METRIC_ID,
        actualValue: Double = 30.0,
        status: ExecutionStatus = ExecutionStatus.DONE,
    ) {
        val (sourceType, sourceId) = source
        val sessionId = SessionId("session-${nextSessionSuffix++}")
        val metricValues =
            if (metricId == null) {
                emptyList()
            } else {
                listOf(
                    SessionMetricValue(
                        id = SessionMetricValueId("${sessionId.value}-metric"),
                        sessionId = sessionId,
                        metricId = metricId,
                        plannedValue = actualValue,
                        actualValue = actualValue,
                        sync = SYNC,
                    ),
                )
            }
        sessionRepository.upsertSessionWithMetricValues(
            Session(
                id = sessionId,
                userId = USER,
                sourceType = sourceType,
                sourceId = sourceId,
                date = date,
                status = status,
                clientEventId = sessionId.value,
                notes = null,
                sync = SYNC,
            ),
            metricValues,
        )
    }

    @Test
    fun `period execution counts each recorded outcome once and compares eligible sessions only`() =
        runTest {
            lifeAreaRepository.seed(lifeArea("health"))
            activityRepository.seed(activity("boxing", LifeAreaId("health")))
            val boxing = ExecutableKind.ACTIVITY to "boxing"
            val ungrouped = ExecutableKind.TASK to "milk"
            seedSession(boxing, LAST_WEEK_DATE)
            seedSession(boxing, THIS_WEEK_DATE)
            seedSession(ungrouped, THIS_WEEK_DATE, status = ExecutionStatus.MISSED)
            seedSession(ungrouped, THIS_WEEK_DATE, metricId = null, status = ExecutionStatus.PARTIAL)
            seedSession(ungrouped, THIS_WEEK_DATE, status = ExecutionStatus.RESCHEDULED)
            seedSession(ungrouped, THIS_WEEK_DATE, status = ExecutionStatus.CANCELLED)
            seedSession(ungrouped, THIS_WEEK_DATE, status = ExecutionStatus.IN_PROGRESS)

            val result = useCase.execute(USER, PERIOD)
            check(result is AppResult.Success)
            val summary = checkNotNull(result.value.execution)
            assertEquals(50.0, summary.rate)
            assertEquals(-50.0, summary.trend)
            assertEquals(
                mapOf(
                    ExecutionStatus.DONE to 1,
                    ExecutionStatus.MISSED to 1,
                    ExecutionStatus.PARTIAL to 1,
                    ExecutionStatus.RESCHEDULED to 1,
                ),
                summary.counts,
            )
        }

    @Test
    fun `attentionMinutes sums duration readings across every source mapped to the same area`() =
        runTest {
            seedDurationMetric(metricRepository)
            lifeAreaRepository.seed(lifeArea("health"))
            activityRepository.seed(activity("boxing", LifeAreaId("health")))
            activityRepository.seed(activity("running", LifeAreaId("health")))
            seedSession(ExecutableKind.ACTIVITY to "boxing", THIS_WEEK_DATE, actualValue = 60.0)
            seedSession(ExecutableKind.ACTIVITY to "running", THIS_WEEK_DATE, actualValue = 30.0)

            val result = useCase.execute(USER, PERIOD)

            check(result is AppResult.Success)
            val health = result.value.areas.single { it.lifeArea?.id == LifeAreaId("health") }
            assertEquals(90.0, health.attentionMinutes)
            assertEquals(2, health.sessionCount)
        }

    @Test
    fun `a session with no duration reading counts toward sessionCount but not attentionMinutes`() =
        runTest {
            seedDurationMetric(metricRepository)
            lifeAreaRepository.seed(lifeArea("health"))
            activityRepository.seed(activity("running", LifeAreaId("health")))
            seedSession(ExecutableKind.ACTIVITY to "running", THIS_WEEK_DATE, metricId = DISTANCE_METRIC_ID)

            val result = useCase.execute(USER, PERIOD)

            check(result is AppResult.Success)
            val health = result.value.areas.single { it.lifeArea?.id == LifeAreaId("health") }
            assertNull(health.attentionMinutes)
            assertEquals(1, health.sessionCount)
        }

    @Test
    fun `a source with no lifeAreaId is grouped into the Unmapped bucket`() =
        runTest {
            seedDurationMetric(metricRepository)
            activityRepository.seed(activity("reading", lifeAreaId = null))
            seedSession(ExecutableKind.ACTIVITY to "reading", THIS_WEEK_DATE, actualValue = 15.0)

            val result = useCase.execute(USER, PERIOD)

            check(result is AppResult.Success)
            val unmapped = result.value.areas.single { it.lifeArea == null }
            assertEquals(15.0, unmapped.attentionMinutes)
        }

    @Test
    fun `an archived Life Area is excluded from the result`() =
        runTest {
            seedDurationMetric(metricRepository)
            lifeAreaRepository.seed(lifeArea("old-hobby", archived = true))
            activityRepository.seed(activity("painting", LifeAreaId("old-hobby")))
            seedSession(ExecutableKind.ACTIVITY to "painting", THIS_WEEK_DATE, actualValue = 35.0)

            val result = useCase.execute(USER, PERIOD)

            check(result is AppResult.Success)
            assertEquals(emptyList<LifeAreaId?>(), result.value.areas.map { it.lifeArea?.id })
            assertEquals(35.0, result.value.recordedMinutes)
        }

    @Test
    fun `a Habit's Life Area is resolved via its linked Activity`() =
        runTest {
            seedDurationMetric(metricRepository)
            lifeAreaRepository.seed(lifeArea("health"))
            activityRepository.seed(activity("gym", LifeAreaId("health")))
            habitRepository.seed(
                Habit(
                    id = HabitId("gym-habit"),
                    userId = USER,
                    activityId = ActivityId("gym"),
                    title = "Go to gym",
                    targetValue = 3.0,
                    metricId = DURATION_METRIC_ID,
                    reminderId = null,
                    archived = false,
                    sync = SYNC,
                ),
            )
            seedSession(ExecutableKind.HABIT to "gym-habit", THIS_WEEK_DATE, actualValue = 45.0)

            val result = useCase.execute(USER, PERIOD)

            check(result is AppResult.Success)
            val health = result.value.areas.single { it.lifeArea?.id == LifeAreaId("health") }
            assertEquals(45.0, health.attentionMinutes)
        }

    @Test
    fun `a Life Area with no qualifying sessions this period is a clean no-data state`() =
        runTest {
            seedDurationMetric(metricRepository)
            lifeAreaRepository.seed(lifeArea("untouched"))

            val result = useCase.execute(USER, PERIOD)

            check(result is AppResult.Success)
            val area = result.value.areas.single { it.lifeArea?.id == LifeAreaId("untouched") }
            assertNull(area.attentionMinutes)
            assertEquals(0, area.sessionCount)
            assertNull(area.executionRate)
            assertNull(area.attentionTrendPercent)
        }

    @Test
    fun `attentionTrendPercent compares this period's attention to the immediately preceding period`() =
        runTest {
            seedDurationMetric(metricRepository)
            lifeAreaRepository.seed(lifeArea("health"))
            activityRepository.seed(activity("boxing", LifeAreaId("health")))
            seedSession(ExecutableKind.ACTIVITY to "boxing", THIS_WEEK_DATE, actualValue = 120.0)
            seedSession(ExecutableKind.ACTIVITY to "boxing", LAST_WEEK_DATE, actualValue = 100.0)

            val result = useCase.execute(USER, PERIOD)

            check(result is AppResult.Success)
            val health = result.value.areas.single { it.lifeArea?.id == LifeAreaId("health") }
            assertEquals(20.0, health.attentionTrendPercent)
        }

    @Test
    fun `attentionTrendPercent is null, not a false -100pct, when last period's attention was explicitly zero`() =
        runTest {
            seedDurationMetric(metricRepository)
            lifeAreaRepository.seed(lifeArea("health"))
            activityRepository.seed(activity("boxing", LifeAreaId("health")))
            seedSession(ExecutableKind.ACTIVITY to "boxing", THIS_WEEK_DATE, actualValue = 60.0)
            seedSession(ExecutableKind.ACTIVITY to "boxing", LAST_WEEK_DATE, actualValue = 0.0)

            val result = useCase.execute(USER, PERIOD)

            check(result is AppResult.Success)
            val health = result.value.areas.single { it.lifeArea?.id == LifeAreaId("health") }
            assertNull(health.attentionTrendPercent)
        }

    @Test
    fun `attentionTrendPercent is null when last period's sessions never recorded a duration reading`() =
        runTest {
            seedDurationMetric(metricRepository)
            lifeAreaRepository.seed(lifeArea("health"))
            activityRepository.seed(activity("boxing", LifeAreaId("health")))
            seedSession(ExecutableKind.ACTIVITY to "boxing", THIS_WEEK_DATE, actualValue = 60.0)
            seedSession(ExecutableKind.ACTIVITY to "boxing", LAST_WEEK_DATE, metricId = DISTANCE_METRIC_ID)

            val result = useCase.execute(USER, PERIOD)

            check(result is AppResult.Success)
            val health = result.value.areas.single { it.lifeArea?.id == LifeAreaId("health") }
            assertNull(health.attentionTrendPercent)
        }
}
