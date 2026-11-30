package com.stepwise.feature.vision

import com.stepwise.core.common.FakeClock
import com.stepwise.core.model.Activity
import com.stepwise.core.model.ActivityId
import com.stepwise.core.model.ExecutableKind
import com.stepwise.core.model.ExecutionStatus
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
import com.stepwise.domain.fake.FakeAuthRepository
import com.stepwise.domain.fake.FakeGoalRepository
import com.stepwise.domain.fake.FakeHabitRepository
import com.stepwise.domain.fake.FakeLifeAreaRepository
import com.stepwise.domain.fake.FakeMetricRepository
import com.stepwise.domain.fake.FakeSessionRepository
import com.stepwise.domain.fake.FakeTaskRepository
import com.stepwise.domain.fake.FakeVisionRepository
import com.stepwise.domain.usecase.GetGoalsUseCase
import com.stepwise.domain.usecase.GetLifeAreasUseCase
import com.stepwise.domain.usecase.GetLifeBalanceUseCase
import com.stepwise.domain.usecase.GetLifePlanOverviewUseCase
import com.stepwise.domain.usecase.GetVisionsUseCase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test

private val NOW = LocalDateTime(2026, 11, 15, 12, 0).toInstant(TimeZone.UTC)
private val OWNER = UserId("owner-1")
private val SYNC = SyncMetadata(updatedAt = NOW, version = 1, deletedAt = null)
private val DURATION_METRIC_ID = MetricId("duration_minutes")

class LifePlanOverviewViewModelTest {
    private val visionRepository = FakeVisionRepository()
    private val lifeAreaRepository = FakeLifeAreaRepository()
    private val goalRepository = FakeGoalRepository()
    private val authRepository = FakeAuthRepository(initialUserId = OWNER)
    private val sessionRepository = FakeSessionRepository()
    private val activityRepository = FakeActivityRepository()
    private val habitRepository = FakeHabitRepository()
    private val taskRepository = FakeTaskRepository()
    private val metricRepository = FakeMetricRepository()
    private val clock = FakeClock(NOW)

    // Derived from the same clock the ViewModel itself reads, not a separately hardcoded date -
    // whatever local date NOW resolves to in this JVM's default time zone, a Session dated
    // `today` is always inside GetLifeBalanceUseCase's own PeriodRange.week(today).
    private val today get() = clock.todayIn(TimeZone.currentSystemDefault())

    @BeforeEach
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
    }

    @AfterEach
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun viewModel() =
        LifePlanOverviewViewModel(
            authRepository,
            GetLifePlanOverviewUseCase(
                GetVisionsUseCase(visionRepository),
                GetLifeAreasUseCase(lifeAreaRepository),
                GetGoalsUseCase(goalRepository),
            ),
            GetLifeBalanceUseCase(
                sessionRepository,
                activityRepository,
                habitRepository,
                taskRepository,
                lifeAreaRepository,
                metricRepository,
                GetLifePlanOverviewUseCase(
                    GetVisionsUseCase(visionRepository),
                    GetLifeAreasUseCase(lifeAreaRepository),
                    GetGoalsUseCase(goalRepository),
                ),
            ),
            clock,
        )

    @Test
    fun `a signed-out user sees SignedOut, not Content or an error`() =
        runTest {
            authRepository.setUserId(null)

            val state = viewModel().state.value

            assertEquals(LifePlanOverviewUiState.SignedOut, state)
        }

    @Test
    fun `a signed-in user with no Life Areas yet sees Content with an empty area list`() =
        runTest {
            val state = viewModel().state.value

            check(state is LifePlanOverviewUiState.Content)
            assertEquals(emptyList<LifeArea>(), state.overview.areas.map { it.lifeArea })
        }

    @Test
    fun `an added Life Area reactively appears in Content without re-fetching`() =
        runTest {
            val vm = viewModel()

            lifeAreaRepository.seed(
                LifeArea(
                    id = LifeAreaId("area-1"),
                    userId = OWNER,
                    name = "Health",
                    icon = null,
                    category = null,
                    sortOrder = 0,
                    archived = false,
                    sync = SyncMetadata(updatedAt = NOW, version = 1, deletedAt = null),
                ),
            )

            val state = vm.state.value
            check(state is LifePlanOverviewUiState.Content)
            assertEquals(1, state.overview.areas.size)
        }

    @Test
    fun `Content carries this week's Life Balance for a Life Area with a qualifying Session`() =
        runTest {
            metricRepository.seed(Metric(id = DURATION_METRIC_ID, key = "duration_minutes", canonicalUnit = "min"))
            lifeAreaRepository.seed(lifeArea("health"))
            activityRepository.seed(
                Activity(
                    id = ActivityId("boxing"),
                    userId = OWNER,
                    lifeAreaId = LifeAreaId("health"),
                    title = "Boxing",
                    icon = null,
                    archived = false,
                    sync = SYNC,
                ),
            )
            seedSession("boxing", actualValue = 60.0)

            val state = viewModel().state.value

            check(state is LifePlanOverviewUiState.Content)
            val balance = state.lifeBalance?.areas?.single { it.lifeArea?.id == LifeAreaId("health") }
            assertEquals(60.0, balance?.attentionMinutes)
        }

    @Test
    fun `a Life Area with no Sessions this period has a null Life Balance signal, not a false zero`() =
        runTest {
            lifeAreaRepository.seed(lifeArea("untouched"))

            val state = viewModel().state.value

            check(state is LifePlanOverviewUiState.Content)
            val balance = state.lifeBalance?.areas?.single { it.lifeArea?.id == LifeAreaId("untouched") }
            assertNull(balance?.attentionMinutes)
            assertEquals(0, balance?.sessionCount)
        }

    private fun lifeArea(id: String): LifeArea =
        LifeArea(
            id = LifeAreaId(id),
            userId = OWNER,
            name = id,
            icon = null,
            category = null,
            sortOrder = 0,
            archived = false,
            sync = SYNC,
        )

    private suspend fun seedSession(
        activityId: String,
        actualValue: Double,
    ) {
        val sessionId = SessionId("session-$activityId")
        sessionRepository.upsertSessionWithMetricValues(
            Session(
                id = sessionId,
                userId = OWNER,
                sourceType = ExecutableKind.ACTIVITY,
                sourceId = activityId,
                date = today,
                status = ExecutionStatus.DONE,
                clientEventId = sessionId.value,
                notes = null,
                sync = SYNC,
            ),
            listOf(
                SessionMetricValue(
                    id = SessionMetricValueId("${sessionId.value}-metric"),
                    sessionId = sessionId,
                    metricId = DURATION_METRIC_ID,
                    plannedValue = actualValue,
                    actualValue = actualValue,
                    sync = SYNC,
                ),
            ),
        )
    }
}
