package com.stepwise.domain.usecase

import com.stepwise.core.calculation.PeriodRange
import com.stepwise.core.common.AppResult
import com.stepwise.core.model.Activity
import com.stepwise.core.model.ActivityId
import com.stepwise.core.model.ExecutableKind
import com.stepwise.core.model.ExecutionStatus
import com.stepwise.core.model.Goal
import com.stepwise.core.model.GoalId
import com.stepwise.core.model.GoalProgressMode
import com.stepwise.core.model.GoalType
import com.stepwise.core.model.Habit
import com.stepwise.core.model.HabitId
import com.stepwise.core.model.LifeArea
import com.stepwise.core.model.LifeAreaId
import com.stepwise.core.model.LifecycleStatus
import com.stepwise.core.model.Metric
import com.stepwise.core.model.MetricId
import com.stepwise.core.model.Session
import com.stepwise.core.model.SessionId
import com.stepwise.core.model.SessionMetricValue
import com.stepwise.core.model.SessionMetricValueId
import com.stepwise.core.model.SyncMetadata
import com.stepwise.core.model.UserId
import com.stepwise.domain.fake.FakeActivityRepository
import com.stepwise.domain.fake.FakeGoalRepository
import com.stepwise.domain.fake.FakeHabitRepository
import com.stepwise.domain.fake.FakeLifeAreaRepository
import com.stepwise.domain.fake.FakeMetricRepository
import com.stepwise.domain.fake.FakeSessionRepository
import com.stepwise.domain.fake.FakeTaskRepository
import com.stepwise.domain.fake.FakeVisionRepository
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

class GetLifeBalanceUseCaseTest {
    private val sessionRepository = FakeSessionRepository()
    private val activityRepository = FakeActivityRepository()
    private val habitRepository = FakeHabitRepository()
    private val taskRepository = FakeTaskRepository()
    private val lifeAreaRepository = FakeLifeAreaRepository()
    private val metricRepository = FakeMetricRepository()
    private val goalRepository = FakeGoalRepository()
    private val visionRepository = FakeVisionRepository()
    private val getLifePlanOverviewUseCase =
        GetLifePlanOverviewUseCase(
            GetVisionsUseCase(visionRepository),
            GetLifeAreasUseCase(lifeAreaRepository),
            GetGoalsUseCase(goalRepository),
        )
    private val useCase =
        GetLifeBalanceUseCase(
            sessionRepository,
            activityRepository,
            habitRepository,
            taskRepository,
            lifeAreaRepository,
            metricRepository,
            getLifePlanOverviewUseCase,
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

    private fun seedDurationMetric() {
        metricRepository.seed(Metric(id = DURATION_METRIC_ID, key = "duration_minutes", canonicalUnit = "min"))
    }

    @Test
    fun `attentionMinutes sums duration readings across every source mapped to the same area`() =
        runTest {
            seedDurationMetric()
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
            seedDurationMetric()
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
            seedDurationMetric()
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
            seedDurationMetric()
            lifeAreaRepository.seed(lifeArea("old-hobby", archived = true))
            activityRepository.seed(activity("painting", LifeAreaId("old-hobby")))
            seedSession(ExecutableKind.ACTIVITY to "painting", THIS_WEEK_DATE)

            val result = useCase.execute(USER, PERIOD)

            check(result is AppResult.Success)
            assertEquals(emptyList<LifeAreaId?>(), result.value.areas.map { it.lifeArea?.id })
        }

    @Test
    fun `a Habit's Life Area is resolved via its linked Activity`() =
        runTest {
            seedDurationMetric()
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
    fun `goalsProgressing and goalsTotal reuse GetLifePlanOverviewUseCase's own goal counts`() =
        runTest {
            seedDurationMetric()
            lifeAreaRepository.seed(lifeArea("health"))
            goalRepository.seed(goal("g1", LifecycleStatus.ACTIVE))
            goalRepository.seed(goal("g2", LifecycleStatus.PAUSED))
            goalRepository.seed(goal("g3", LifecycleStatus.ARCHIVED))

            val result = useCase.execute(USER, PERIOD)

            check(result is AppResult.Success)
            val health = result.value.areas.single { it.lifeArea?.id == LifeAreaId("health") }
            assertEquals(1, health.goalsProgressing)
            assertEquals(2, health.goalsTotal)
        }

    @Test
    fun `a Life Area with no qualifying sessions this period is a clean no-data state`() =
        runTest {
            seedDurationMetric()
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
            seedDurationMetric()
            lifeAreaRepository.seed(lifeArea("health"))
            activityRepository.seed(activity("boxing", LifeAreaId("health")))
            seedSession(ExecutableKind.ACTIVITY to "boxing", THIS_WEEK_DATE, actualValue = 120.0)
            seedSession(ExecutableKind.ACTIVITY to "boxing", LAST_WEEK_DATE, actualValue = 100.0)

            val result = useCase.execute(USER, PERIOD)

            check(result is AppResult.Success)
            val health = result.value.areas.single { it.lifeArea?.id == LifeAreaId("health") }
            assertEquals(20.0, health.attentionTrendPercent)
        }

    private fun goal(
        id: String,
        status: LifecycleStatus,
    ): Goal =
        Goal(
            id = GoalId(id),
            userId = USER,
            lifeAreaId = LifeAreaId("health"),
            projectId = null,
            title = id,
            type = GoalType.CUMULATIVE,
            progressMode = GoalProgressMode.MILESTONES,
            targetValue = null,
            unit = null,
            deadline = null,
            priority = null,
            category = null,
            description = null,
            status = status,
            createdAt = NOW,
            sync = SYNC,
        )
}
