package com.stepwise.feature.progress

import androidx.lifecycle.viewModelScope
import com.stepwise.core.calculation.PeriodKind
import com.stepwise.core.common.DomainEvent
import com.stepwise.core.common.DomainEventBusImpl
import com.stepwise.core.common.FakeClock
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
import com.stepwise.core.model.LifeArea
import com.stepwise.core.model.LifeAreaId
import com.stepwise.core.model.LifecycleStatus
import com.stepwise.core.model.Metric
import com.stepwise.core.model.MetricId
import com.stepwise.core.model.Milestone
import com.stepwise.core.model.MilestoneId
import com.stepwise.core.model.ProgressSourceKind
import com.stepwise.core.model.Session
import com.stepwise.core.model.SessionId
import com.stepwise.core.model.SessionIdentity
import com.stepwise.core.model.SessionMetricValue
import com.stepwise.core.model.SyncMetadata
import com.stepwise.core.model.UserId
import com.stepwise.domain.fake.FakeActivityRepository
import com.stepwise.domain.fake.FakeAuthRepository
import com.stepwise.domain.fake.FakeGoalActivityLinkRepository
import com.stepwise.domain.fake.FakeGoalRepository
import com.stepwise.domain.fake.FakeHabitRepository
import com.stepwise.domain.fake.FakeLifeAreaRepository
import com.stepwise.domain.fake.FakeMetricRepository
import com.stepwise.domain.fake.FakeMilestoneRepository
import com.stepwise.domain.fake.FakeSessionRepository
import com.stepwise.domain.fake.FakeTaskRepository
import com.stepwise.domain.usecase.DeleteSessionUseCase
import com.stepwise.domain.usecase.GetActivitiesUseCase
import com.stepwise.domain.usecase.GetActivityStatsUseCase
import com.stepwise.domain.usecase.GetGoalProgressUseCase
import com.stepwise.domain.usecase.GetGoalsUseCase
import com.stepwise.domain.usecase.GetHabitsUseCase
import com.stepwise.domain.usecase.GetLifeBalanceUseCase
import com.stepwise.domain.usecase.GetLifetimePracticeHoursUseCase
import com.stepwise.domain.usecase.GetMetricsUseCase
import com.stepwise.domain.usecase.GetSessionHistoryUseCase
import com.stepwise.domain.usecase.LifetimePracticeEntry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test

private val NOW = LocalDateTime(2026, 11, 20, 12, 0).toInstant(TimeZone.UTC)
private val OWNER = UserId("owner-1")
private val SYNC = SyncMetadata(updatedAt = NOW, version = 1, deletedAt = null)

private fun goal(
    id: String,
    title: String,
): Goal =
    Goal(
        id = GoalId(id),
        userId = OWNER,
        lifeAreaId = null,
        projectId = null,
        title = title,
        type = GoalType.CUMULATIVE,
        progressMode = GoalProgressMode.MILESTONES,
        targetValue = null,
        unit = null,
        deadline = null,
        priority = null,
        category = null,
        description = null,
        status = LifecycleStatus.ACTIVE,
        createdAt = NOW,
        sync = SYNC,
    )

private fun milestone(
    goalId: GoalId,
    completed: Boolean,
): Milestone =
    Milestone(
        id = MilestoneId("${goalId.value}-milestone"),
        goalId = goalId,
        title = "Step one",
        sortOrder = 0,
        weight = 1.0,
        isBinary = true,
        completed = completed,
        progressPercent = null,
        sync = SYNC,
    )

private fun activity(
    id: String,
    title: String,
): Activity =
    Activity(
        id = ActivityId(id),
        userId = OWNER,
        lifeAreaId = null,
        title = title,
        icon = null,
        archived = false,
        sync = SYNC,
    )

private fun lifeArea(
    id: String,
    name: String,
): LifeArea =
    LifeArea(
        id = LifeAreaId(id),
        userId = OWNER,
        name = name,
        icon = null,
        category = null,
        sortOrder = 0,
        archived = false,
        sync = SYNC,
    )

class ProgressViewModelTest {
    private val authRepository = FakeAuthRepository(initialUserId = OWNER)
    private val goalRepository = FakeGoalRepository()
    private val milestoneRepository = FakeMilestoneRepository()
    private val goalActivityLinkRepository = FakeGoalActivityLinkRepository()
    private val activityRepository = FakeActivityRepository()
    private val habitRepository = FakeHabitRepository()
    private val taskRepository = FakeTaskRepository()
    private val sessionRepository = FakeSessionRepository()
    private val lifeAreaRepository = FakeLifeAreaRepository()
    private val metricRepository = FakeMetricRepository()
    private val clock = FakeClock(NOW)
    private val domainEventBus = DomainEventBusImpl()
    private var createdViewModel: ProgressViewModel? = null

    @BeforeEach
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
    }

    @AfterEach
    fun tearDown() {
        createdViewModel?.viewModelScope?.cancel()
        Dispatchers.resetMain()
    }

    private fun viewModel(): ProgressViewModel {
        val sessionHistoryUseCase =
            GetSessionHistoryUseCase(taskRepository, activityRepository, habitRepository, sessionRepository)
        return ProgressViewModel(
            authRepository = authRepository,
            getGoalsUseCase = GetGoalsUseCase(goalRepository),
            getGoalProgressUseCase =
                GetGoalProgressUseCase(
                    goalRepository,
                    milestoneRepository,
                    goalActivityLinkRepository,
                    sessionRepository,
                    taskRepository,
                    metricRepository,
                ),
            getActivitiesUseCase = GetActivitiesUseCase(activityRepository),
            getHabitsUseCase = GetHabitsUseCase(habitRepository),
            getActivityStatsUseCase = GetActivityStatsUseCase(sessionHistoryUseCase, sessionRepository),
            getLifeBalanceUseCase =
                GetLifeBalanceUseCase(
                    sessionRepository,
                    activityRepository,
                    habitRepository,
                    taskRepository,
                    lifeAreaRepository,
                    metricRepository,
                ),
            getLifetimePracticeHoursUseCase =
                GetLifetimePracticeHoursUseCase(sessionRepository, GetMetricsUseCase(metricRepository)),
            clock = clock,
            domainEventBus = domainEventBus,
        ).also { createdViewModel = it }
    }

    @Test
    fun `loads Goals by default, with a completed Milestone giving 100 percent`() =
        runTest {
            val goal = goal("goal-1", "Run a marathon")
            goalRepository.seed(goal)
            milestoneRepository.seed(milestone(goal.id, completed = true))

            val state = viewModel().state.value

            check(state is ProgressUiState.Content)
            assertEquals(ProgressCategory.GOALS, state.category)
            assertEquals(listOf("goal-1"), state.goals.map { it.goalId.value })
            assertEquals(100.0, state.goals.single().percent)
        }

    @Test
    fun `switching to Activities loads that category's rows`() =
        runTest {
            activityRepository.seed(activity("activity-1", "Boxing"))
            val viewModel = viewModel()

            viewModel.onCategoryChanged(ProgressCategory.ACTIVITIES)
            val state = viewModel.state.value

            check(state is ProgressUiState.Content)
            assertEquals(ProgressCategory.ACTIVITIES, state.category)
            assertEquals(listOf("activity-1"), state.activities.map { it.sourceId })
        }

    @Test
    fun `switching to Life Areas loads that category's rows`() =
        runTest {
            lifeAreaRepository.seed(lifeArea("area-1", "Health"))
            val viewModel = viewModel()

            viewModel.onCategoryChanged(ProgressCategory.LIFE_AREAS)
            val state = viewModel.state.value

            check(state is ProgressUiState.Content)
            assertEquals(ProgressCategory.LIFE_AREAS, state.category)
            assertEquals(listOf("area-1"), state.lifeAreas.map { it.lifeAreaId.value })
        }

    @Test
    fun `changing the period reloads the current category`() =
        runTest {
            val goal = goal("goal-1", "Run a marathon")
            goalRepository.seed(goal)
            milestoneRepository.seed(milestone(goal.id, completed = false))
            val viewModel = viewModel()

            viewModel.onPeriodChanged(PeriodKind.MONTH)
            val state = viewModel.state.value

            check(state is ProgressUiState.Content)
            assertEquals(PeriodKind.MONTH, state.period)
            assertEquals(0.0, state.goals.single().percent)
        }

    @Test
    fun `deleting a linked session refreshes open Goals progress in the selected period`() =
        runTest {
            val goal = goal("goal-1", "Run").copy(progressMode = GoalProgressMode.METRIC, targetValue = 100.0)
            goalRepository.seed(goal)
            val metricId = MetricId("duration_minutes")
            goalActivityLinkRepository.seed(
                GoalActivityLink(
                    id = GoalActivityLinkId("link-1"),
                    sourceType = ProgressSourceKind.ACTIVITY,
                    sourceId = "activity-1",
                    goalId = goal.id,
                    metricId = metricId,
                    sync = SYNC,
                ),
            )
            val sessionId = SessionId("session-1")
            val session =
                Session(
                    id = sessionId,
                    userId = OWNER,
                    sourceType = ExecutableKind.ACTIVITY,
                    sourceId = "activity-1",
                    date = LocalDate(2026, 11, 20),
                    status = ExecutionStatus.DONE,
                    clientEventId = "event-1",
                    notes = null,
                    sync = SYNC,
                )
            val metric =
                SessionMetricValue(
                    id = SessionIdentity.deterministicMetricValueId(sessionId, metricId),
                    sessionId = sessionId,
                    metricId = metricId,
                    plannedValue = null,
                    actualValue = 60.0,
                    sync = SYNC,
                )
            sessionRepository.upsertSessionWithMetricValues(session, listOf(metric))
            val viewModel = viewModel()
            viewModel.onPeriodChanged(PeriodKind.MONTH)
            val before = viewModel.state.value as ProgressUiState.Content
            assertEquals(60.0, before.goals.single().percent)

            DeleteSessionUseCase(sessionRepository, clock, domainEventBus).execute(OWNER, sessionId)
            testScheduler.runCurrent()

            val after = viewModel.state.value as ProgressUiState.Content
            assertEquals(0.0, after.goals.single().percent)
            assertEquals(PeriodKind.MONTH, after.period)
        }

    // ARCHITECTURE.md's own named test strategy for P11 ("secondary map/optional controls") is
    // ProgressiveDisclosureUiTest - covered here rather than in a separate file, since this
    // existing ProgressViewModelTest already owns every other ProgressViewModel behavior.
    @Test
    fun `lifetime hours are not loaded until the Activities category's own section is expanded`() =
        runTest {
            activityRepository.seed(activity("activity-1", "Boxing"))
            seedTimedSession("activity-1", 90.0)
            val viewModel = viewModel()
            viewModel.onCategoryChanged(ProgressCategory.ACTIVITIES)

            val state = viewModel.state.value as ProgressUiState.Content
            assertEquals(false, state.lifetimeHoursExpanded)
            assertEquals(emptyList<LifetimePracticeEntry>(), state.lifetimeHours)
        }

    // Titles are no longer resolved here (FB-W10 logic review, MEDIUM: baking a title in at load
    // time raced against `loadActivities`' own independent load) - ProgressRows.kt resolves the
    // title at render time instead, so this state only needs to hold the raw entry.
    @Test
    fun `expanding lifetime hours loads its measured minutes`() =
        runTest {
            activityRepository.seed(activity("activity-1", "Boxing"))
            seedTimedSession("activity-1", 90.0)
            val viewModel = viewModel()
            viewModel.onCategoryChanged(ProgressCategory.ACTIVITIES)

            viewModel.onLifetimeHoursToggled()

            val state = viewModel.state.value as ProgressUiState.Content
            assertEquals(true, state.lifetimeHoursExpanded)
            assertEquals(listOf(LifetimePracticeEntry("activity-1", 90.0)), state.lifetimeHours)
        }

    @Test
    fun `a Habit timed with the same duration metric never leaks into this Activities-only section`() =
        runTest {
            activityRepository.seed(activity("activity-1", "Boxing"))
            seedTimedSession("activity-1", 90.0)
            seedTimedSession("habit-1", 20.0, sourceType = ExecutableKind.HABIT)
            val viewModel = viewModel()
            viewModel.onCategoryChanged(ProgressCategory.ACTIVITIES)

            viewModel.onLifetimeHoursToggled()

            val state = viewModel.state.value as ProgressUiState.Content
            assertEquals(listOf(LifetimePracticeEntry("activity-1", 90.0)), state.lifetimeHours)
        }

    // FB-W10 user-flow review (HIGH): every other section on this screen already refreshes on a
    // Session DataChanged event (e.g. a Timer stop) - Lifetime Hours was the one silent exception.
    @Test
    fun `lifetime hours refresh when a Session changes while the section is expanded`() =
        runTest {
            activityRepository.seed(activity("activity-1", "Boxing"))
            seedTimedSession("activity-1", 90.0)
            val viewModel = viewModel()
            viewModel.onCategoryChanged(ProgressCategory.ACTIVITIES)
            viewModel.onLifetimeHoursToggled()
            check((viewModel.state.value as ProgressUiState.Content).lifetimeHours.single().totalMinutes == 90.0)

            seedTimedSession("activity-1", 15.0, sessionId = "session-activity-1-extra")
            domainEventBus.publish(DomainEvent.DataChanged(entityKind = "Session"))
            testScheduler.runCurrent()

            val state = viewModel.state.value as ProgressUiState.Content
            assertEquals(105.0, state.lifetimeHours.single().totalMinutes)
        }

    @Test
    fun `lifetime hours do not refresh on a Session change while the section is collapsed`() =
        runTest {
            activityRepository.seed(activity("activity-1", "Boxing"))
            seedTimedSession("activity-1", 90.0)
            val viewModel = viewModel()
            viewModel.onCategoryChanged(ProgressCategory.ACTIVITIES)

            domainEventBus.publish(DomainEvent.DataChanged(entityKind = "Session"))
            testScheduler.runCurrent()

            val state = viewModel.state.value as ProgressUiState.Content
            assertEquals(false, state.isLoadingLifetimeHours)
            assertEquals(emptyList<LifetimePracticeEntry>(), state.lifetimeHours)
        }

    @Test
    fun `collapsing and re-expanding does not reload - toggling just flips visibility`() =
        runTest {
            activityRepository.seed(activity("activity-1", "Boxing"))
            seedTimedSession("activity-1", 90.0)
            val viewModel = viewModel()
            viewModel.onCategoryChanged(ProgressCategory.ACTIVITIES)
            viewModel.onLifetimeHoursToggled()

            viewModel.onLifetimeHoursToggled()
            val collapsed = viewModel.state.value as ProgressUiState.Content
            assertEquals(false, collapsed.lifetimeHoursExpanded)
            assertEquals(listOf(LifetimePracticeEntry("activity-1", 90.0)), collapsed.lifetimeHours)

            viewModel.onLifetimeHoursToggled()
            val expandedAgain = viewModel.state.value as ProgressUiState.Content
            assertEquals(true, expandedAgain.lifetimeHoursExpanded)
        }

    @Test
    fun `leaving the Activities category collapses and discards the lifetime-hours section`() =
        runTest {
            activityRepository.seed(activity("activity-1", "Boxing"))
            seedTimedSession("activity-1", 90.0)
            val viewModel = viewModel()
            viewModel.onCategoryChanged(ProgressCategory.ACTIVITIES)
            viewModel.onLifetimeHoursToggled()

            viewModel.onCategoryChanged(ProgressCategory.GOALS)

            val state = viewModel.state.value as ProgressUiState.Content
            assertEquals(false, state.lifetimeHoursExpanded)
            assertEquals(false, state.isLoadingLifetimeHours)
            assertEquals(emptyList<LifetimePracticeEntry>(), state.lifetimeHours)
        }

    @Test
    fun `toggling outside the Activities category is a no-op`() =
        runTest {
            val viewModel = viewModel()
            check((viewModel.state.value as ProgressUiState.Content).category == ProgressCategory.GOALS)

            viewModel.onLifetimeHoursToggled()

            val state = viewModel.state.value as ProgressUiState.Content
            assertEquals(false, state.lifetimeHoursExpanded)
        }

    private suspend fun seedTimedSession(
        activityId: String,
        minutes: Double,
        sourceType: ExecutableKind = ExecutableKind.ACTIVITY,
        sessionId: String = "session-$activityId",
    ) {
        val durationMetricId = MetricId("duration_minutes")
        metricRepository.seed(Metric(durationMetricId, "duration_minutes", "minutes"))
        val id = SessionId(sessionId)
        val session =
            Session(
                id = id,
                userId = OWNER,
                sourceType = sourceType,
                sourceId = activityId,
                date = LocalDate(2026, 11, 20),
                status = ExecutionStatus.DONE,
                clientEventId = "event-$sessionId",
                notes = null,
                sync = SYNC,
            )
        val metric =
            SessionMetricValue(
                id = SessionIdentity.deterministicMetricValueId(id, durationMetricId),
                sessionId = id,
                metricId = durationMetricId,
                plannedValue = null,
                actualValue = minutes,
                sync = SYNC,
            )
        sessionRepository.upsertSessionWithMetricValues(session, listOf(metric))
    }

    @Test
    fun `a signed-out user sees SignedOut`() =
        runTest {
            authRepository.setUserId(null)

            val state = viewModel().state.value

            assertEquals(ProgressUiState.SignedOut, state)
        }
}
