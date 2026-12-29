package com.stepwise.domain.usecase

import com.stepwise.core.calculation.PaceForecastResult
import com.stepwise.core.common.AppError
import com.stepwise.core.common.AppResult
import com.stepwise.core.common.FakeClock
import com.stepwise.core.common.plusDays
import com.stepwise.core.model.Activity
import com.stepwise.core.model.ActivityId
import com.stepwise.core.model.ExecutableKind
import com.stepwise.core.model.ExecutionStatus
import com.stepwise.core.model.Goal
import com.stepwise.core.model.GoalActivityLink
import com.stepwise.core.model.GoalActivityLinkId
import com.stepwise.core.model.GoalId
import com.stepwise.core.model.GoalProgressMode
import com.stepwise.core.model.GoalType
import com.stepwise.core.model.LifecycleStatus
import com.stepwise.core.model.MetricId
import com.stepwise.core.model.ProgressSourceKind
import com.stepwise.core.model.Session
import com.stepwise.core.model.SessionId
import com.stepwise.core.model.SessionMetricValue
import com.stepwise.core.model.SessionMetricValueId
import com.stepwise.core.model.SyncMetadata
import com.stepwise.core.model.UserId
import com.stepwise.domain.fake.FakeActivityRepository
import com.stepwise.domain.fake.FakeGoalActivityLinkRepository
import com.stepwise.domain.fake.FakeGoalRepository
import com.stepwise.domain.fake.FakeHabitRepository
import com.stepwise.domain.fake.FakeMetricRepository
import com.stepwise.domain.fake.FakeMilestoneRepository
import com.stepwise.domain.fake.FakeSessionRepository
import com.stepwise.domain.fake.FakeTaskRepository
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import kotlin.time.Instant

private val TODAY = LocalDate(2026, 11, 30)
private val NOW = Instant.fromEpochMilliseconds(1_000_000)
private val USER = UserId("user-1")
private val OTHER_USER = UserId("user-2")
private val SYNC = SyncMetadata(updatedAt = NOW, version = 1, deletedAt = null)
private val GOAL_ID = GoalId("goal-1")
private val DURATION_METRIC = MetricId("duration_minutes")

private fun goal(
    progressMode: GoalProgressMode = GoalProgressMode.METRIC,
    targetValue: Double? = 100.0,
    deadline: LocalDate? = TODAY.plusDays(98),
    createdOn: LocalDate = TODAY.minusWeeks(24),
    status: LifecycleStatus = LifecycleStatus.ACTIVE,
): Goal =
    Goal(
        id = GOAL_ID,
        userId = USER,
        lifeAreaId = null,
        projectId = null,
        title = "100 Hours Boxing",
        type = GoalType.CUMULATIVE,
        progressMode = progressMode,
        targetValue = targetValue,
        unit = "hours",
        deadline = deadline,
        priority = null,
        category = null,
        description = null,
        status = status,
        createdAt = Instant.fromEpochMilliseconds(createdOn.toEpochDays().toLong() * MILLIS_PER_DAY),
        sync = SYNC,
    )

private fun LocalDate.minusWeeks(weeks: Int): LocalDate = LocalDate.fromEpochDays(toEpochDays() - weeks * 7)

private const val MILLIS_PER_DAY = 86_400_000L

class GetGoalPaceForecastUseCaseTest {
    private val goalRepository = FakeGoalRepository()
    private val milestoneRepository = FakeMilestoneRepository()
    private val goalActivityLinkRepository = FakeGoalActivityLinkRepository()
    private val sessionRepository = FakeSessionRepository()
    private val taskRepository = FakeTaskRepository()
    private val getGoalProgressUseCase =
        GetGoalProgressUseCase(
            goalRepository,
            milestoneRepository,
            goalActivityLinkRepository,
            sessionRepository,
            taskRepository,
            FakeMetricRepository(),
        )
    private val clock = FakeClock(Instant.fromEpochMilliseconds(TODAY.toEpochDays().toLong() * MILLIS_PER_DAY))
    private val useCase = GetGoalPaceForecastUseCase(goalRepository, getGoalProgressUseCase, clock)

    private suspend fun seedProgress(actualValue: Double) {
        val link =
            GoalActivityLink(
                id = GoalActivityLinkId("link-1"),
                sourceType = ProgressSourceKind.ACTIVITY,
                sourceId = "activity-1",
                goalId = GOAL_ID,
                metricId = DURATION_METRIC,
                sync = SYNC,
            )
        goalActivityLinkRepository.seed(link)
        val sessionId = SessionId("session-1")
        sessionRepository.upsertSessionWithMetricValues(
            Session(
                id = sessionId,
                userId = USER,
                sourceType = ExecutableKind.ACTIVITY,
                sourceId = "activity-1",
                date = TODAY,
                status = ExecutionStatus.DONE,
                clientEventId = sessionId.value,
                notes = null,
                sync = SYNC,
            ),
            listOf(
                SessionMetricValue(
                    id = SessionMetricValueId("${sessionId.value}-metric"),
                    sessionId = sessionId,
                    metricId = DURATION_METRIC,
                    plannedValue = null,
                    actualValue = actualValue,
                    sync = SYNC,
                ),
            ),
        )
    }

    @Test
    fun `goal weekly bars count a session once across metrics and restrict links to the owner`() =
        runTest {
            goalRepository.seed(goal())
            seedProgress(4.0)
            val activities = FakeActivityRepository()
            activities.seed(Activity(ActivityId("activity-1"), USER, null, "Walk", null, false, SYNC))
            goalActivityLinkRepository.seed(
                GoalActivityLink(
                    GoalActivityLinkId("link-2"),
                    ProgressSourceKind.ACTIVITY,
                    "activity-1",
                    GOAL_ID,
                    MetricId("distance"),
                    SYNC,
                ),
            )
            activities.seed(Activity(ActivityId("other"), OTHER_USER, null, "Private", null, false, SYNC))
            goalActivityLinkRepository.seed(
                GoalActivityLink(
                    GoalActivityLinkId("other-link"),
                    ProgressSourceKind.ACTIVITY,
                    "other",
                    GOAL_ID,
                    DURATION_METRIC,
                    SYNC,
                ),
            )
            val sources =
                GetGoalSourcesUseCase(
                    goalRepository,
                    goalActivityLinkRepository,
                    GoalSourceReader(activities, FakeHabitRepository()),
                    taskRepository,
                    sessionRepository,
                )
            val result = sources.execute(USER, GOAL_ID, TODAY)
            check(result is AppResult.Success)
            assertEquals(
                "Walk",
                result.value.rows
                    .single()
                    .title,
            )
            assertEquals(listOf(0, 0, 0, 0, 1), result.value.weeks.map { it.second })
            assertTrue(sources.execute(OTHER_USER, GOAL_ID, TODAY) is AppResult.Failure)
        }

    @Test
    fun `a Goal owned by a different user is rejected`() =
        runTest {
            goalRepository.seed(goal().copy(userId = OTHER_USER))

            val result = useCase.execute(USER, GOAL_ID, TimeZone.UTC)

            check(result is AppResult.Failure)
            assertTrue(result.error is AppError.Auth)
        }

    @Test
    fun `METRIC mode with history and a future deadline returns OnTrack, wired through from GetGoalProgressUseCase`() =
        runTest {
            goalRepository.seed(goal())
            seedProgress(72.0)

            val result = useCase.execute(USER, GOAL_ID, TimeZone.UTC)

            check(result is AppResult.Success)
            check(result.value is PaceForecastResult.OnTrack)
            assertEquals(28.0, (result.value as PaceForecastResult.OnTrack).remaining)
        }

    @Test
    fun `TARGET_VALUE mode with no readings yet flows a null currentValue through to NoHistoryYet`() =
        runTest {
            goalRepository.seed(goal(progressMode = GoalProgressMode.TARGET_VALUE))
            // No link, no session seeded - GetGoalProgressUseCase returns currentValue = null.

            val result = useCase.execute(USER, GOAL_ID, TimeZone.UTC)

            check(result is AppResult.Success)
            assertEquals(PaceForecastResult.NoHistoryYet, result.value)
        }

    @Test
    fun `FREQUENCY mode is NotApplicable, not an error`() =
        runTest {
            goalRepository.seed(goal(progressMode = GoalProgressMode.FREQUENCY))

            val result = useCase.execute(USER, GOAL_ID, TimeZone.UTC)

            check(result is AppResult.Success)
            assertEquals(PaceForecastResult.NotApplicable, result.value)
        }

    @Test
    fun `MANUAL mode is NotApplicable - never reaches GetGoalProgressUseCase's own MANUAL failure`() =
        runTest {
            // GetGoalProgressUseCase.execute would return AppResult.Failure for MANUAL; this
            // confirms PaceForecast's own NotApplicable short-circuit never calls it for MANUAL.
            // targetValue/deadline are both left at their (non-null) defaults deliberately - a
            // Goal that would otherwise be fully eligible - so this isolates the progressMode
            // check itself, rather than also failing on a missing targetValue for the same result.
            // If it did call through, this would fail with an AppError.Domain failure instead of
            // a clean NotApplicable success.
            goalRepository.seed(goal(progressMode = GoalProgressMode.MANUAL))

            val result = useCase.execute(USER, GOAL_ID, TimeZone.UTC)

            check(result is AppResult.Success)
            assertEquals(PaceForecastResult.NotApplicable, result.value)
        }

    @Test
    fun `a Goal with no deadline is NotApplicable`() =
        runTest {
            goalRepository.seed(goal(deadline = null))
            seedProgress(72.0)

            val result = useCase.execute(USER, GOAL_ID, TimeZone.UTC)

            check(result is AppResult.Success)
            assertEquals(PaceForecastResult.NotApplicable, result.value)
        }

    @Test
    fun `a PAUSED Goal is NotApplicable`() =
        runTest {
            goalRepository.seed(goal(status = LifecycleStatus.PAUSED))
            seedProgress(72.0)

            val result = useCase.execute(USER, GOAL_ID, TimeZone.UTC)

            check(result is AppResult.Success)
            assertEquals(PaceForecastResult.NotApplicable, result.value)
        }
}
