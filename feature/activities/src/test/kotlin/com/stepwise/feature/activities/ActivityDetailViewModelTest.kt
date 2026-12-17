package com.stepwise.feature.activities

import androidx.lifecycle.SavedStateHandle
import com.stepwise.core.common.AppResult
import com.stepwise.core.common.DomainEventBusImpl
import com.stepwise.core.common.FakeClock
import com.stepwise.core.common.FakeIdGenerator
import com.stepwise.core.model.Activity
import com.stepwise.core.model.ActivityId
import com.stepwise.core.model.ExecutableKind
import com.stepwise.core.model.ExecutionStatus
import com.stepwise.core.model.Goal
import com.stepwise.core.model.GoalId
import com.stepwise.core.model.GoalProgressMode
import com.stepwise.core.model.GoalType
import com.stepwise.core.model.LifecycleStatus
import com.stepwise.core.model.Metric
import com.stepwise.core.model.MetricId
import com.stepwise.core.model.ProgressSourceKind
import com.stepwise.core.model.SyncMetadata
import com.stepwise.core.model.UserId
import com.stepwise.domain.fake.FakeActivityRepository
import com.stepwise.domain.fake.FakeAuthRepository
import com.stepwise.domain.fake.FakeGoalActivityLinkRepository
import com.stepwise.domain.fake.FakeGoalRepository
import com.stepwise.domain.fake.FakeHabitRepository
import com.stepwise.domain.fake.FakeLifeAreaRepository
import com.stepwise.domain.fake.FakeMetricRepository
import com.stepwise.domain.fake.FakeRecurrenceOccurrenceRepository
import com.stepwise.domain.fake.FakeRecurrenceRuleRepository
import com.stepwise.domain.fake.FakeSessionRepository
import com.stepwise.domain.fake.FakeTaskRepository
import com.stepwise.domain.usecase.CancelTimerUseCase
import com.stepwise.domain.usecase.CompleteOccurrenceUseCase
import com.stepwise.domain.usecase.DeleteSessionUseCase
import com.stepwise.domain.usecase.EditActivityUseCase
import com.stepwise.domain.usecase.EditSessionUseCase
import com.stepwise.domain.usecase.GetActiveTimerUseCase
import com.stepwise.domain.usecase.GetGoalLinksForSourceUseCase
import com.stepwise.domain.usecase.GetGoalsUseCase
import com.stepwise.domain.usecase.GetMetricsUseCase
import com.stepwise.domain.usecase.GetSessionHistoryUseCase
import com.stepwise.domain.usecase.GetSessionMetricValuesUseCase
import com.stepwise.domain.usecase.LinkActivityToGoalCommand
import com.stepwise.domain.usecase.LinkActivityToGoalUseCase
import com.stepwise.domain.usecase.MetricResolver
import com.stepwise.domain.usecase.ObserveActivityUseCase
import com.stepwise.domain.usecase.PauseTimerUseCase
import com.stepwise.domain.usecase.ResumeTimerUseCase
import com.stepwise.domain.usecase.StartTimerUseCase
import com.stepwise.domain.usecase.StopTimerUseCase
import com.stepwise.domain.usecase.UnlinkActivityFromGoalUseCase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import kotlin.time.Duration.Companion.minutes

private val NOW = LocalDateTime(2026, 11, 15, 12, 0).toInstant(TimeZone.UTC)
private val OWNER = UserId("owner-1")
private val ACTIVITY_ID = ActivityId("activity-1")
private val GOAL_ID = GoalId("goal-1")
private val COUNT_METRIC = Metric(id = MetricId("count"), key = "count", canonicalUnit = "x")
private val DURATION_METRIC = Metric(id = MetricId("duration_minutes"), key = "duration_minutes", canonicalUnit = "min")

private fun activity(): Activity =
    Activity(
        id = ACTIVITY_ID,
        userId = OWNER,
        lifeAreaId = null,
        title = "Boxing",
        icon = null,
        archived = false,
        sync = SyncMetadata(updatedAt = NOW, version = 1, deletedAt = null),
    )

private fun goal(): Goal =
    Goal(
        id = GOAL_ID,
        userId = OWNER,
        lifeAreaId = null,
        projectId = null,
        title = "100 Hours Boxing",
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
        sync = SyncMetadata(updatedAt = NOW, version = 1, deletedAt = null),
    )

class ActivityDetailViewModelTest {
    private val activityRepository = FakeActivityRepository()
    private val habitRepository = FakeHabitRepository()
    private val taskRepository = FakeTaskRepository()
    private val lifeAreaRepository = FakeLifeAreaRepository()
    private val goalRepository = FakeGoalRepository()
    private val goalActivityLinkRepository = FakeGoalActivityLinkRepository()
    private val metricRepository = FakeMetricRepository()
    private val sessionRepository = FakeSessionRepository()
    private val ruleRepository = FakeRecurrenceRuleRepository()
    private val occurrenceRepository = FakeRecurrenceOccurrenceRepository()
    private val authRepository = FakeAuthRepository(initialUserId = OWNER)

    private val observeActivityUseCase = ObserveActivityUseCase(activityRepository)
    private val getGoalLinksForSourceUseCase =
        GetGoalLinksForSourceUseCase(activityRepository, habitRepository, goalActivityLinkRepository)
    private val getGoalsUseCase = GetGoalsUseCase(goalRepository)
    private val getMetricsUseCase = GetMetricsUseCase(metricRepository)
    private val getSessionHistoryUseCase =
        GetSessionHistoryUseCase(taskRepository, activityRepository, habitRepository, sessionRepository)
    private val getSessionMetricValuesUseCase = GetSessionMetricValuesUseCase(sessionRepository)
    private val editActivityUseCase = EditActivityUseCase(activityRepository, lifeAreaRepository, FakeClock(NOW))
    private val linkActivityToGoalUseCase =
        LinkActivityToGoalUseCase(
            activityRepository,
            habitRepository,
            goalRepository,
            metricRepository,
            goalActivityLinkRepository,
            FakeIdGenerator(),
            FakeClock(NOW),
        )
    private val unlinkActivityFromGoalUseCase =
        UnlinkActivityFromGoalUseCase(goalRepository, goalActivityLinkRepository, FakeClock(NOW))
    private val completeOccurrenceUseCase =
        CompleteOccurrenceUseCase(
            metricResolver = MetricResolver(taskRepository, activityRepository, habitRepository),
            recurrenceRuleRepository = ruleRepository,
            recurrenceOccurrenceRepository = occurrenceRepository,
            sessionRepository = sessionRepository,
            taskRepository = taskRepository,
            idGenerator = FakeIdGenerator(),
            clock = FakeClock(NOW),
            domainEventBus = DomainEventBusImpl(),
        )
    private val editSessionUseCase = EditSessionUseCase(sessionRepository, FakeClock(NOW), DomainEventBusImpl())
    private val deleteSessionUseCase = DeleteSessionUseCase(sessionRepository, FakeClock(NOW), DomainEventBusImpl())
    private val timerClock = FakeClock(NOW)
    private val getActiveTimerUseCase = GetActiveTimerUseCase(sessionRepository)
    private val startTimerUseCase =
        StartTimerUseCase(activityRepository, sessionRepository, FakeIdGenerator(), timerClock, DomainEventBusImpl())
    private val pauseTimerUseCase = PauseTimerUseCase(sessionRepository, timerClock, DomainEventBusImpl())
    private val resumeTimerUseCase = ResumeTimerUseCase(sessionRepository, timerClock, DomainEventBusImpl())
    private val stopTimerUseCase = StopTimerUseCase(sessionRepository, completeOccurrenceUseCase, timerClock)
    private val cancelTimerUseCase = CancelTimerUseCase(sessionRepository, deleteSessionUseCase)

    @BeforeEach
    fun setUp() {
        metricRepository.seed(COUNT_METRIC)
        Dispatchers.setMain(UnconfinedTestDispatcher())
    }

    @AfterEach
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun viewModel(
        activityId: ActivityId = ACTIVITY_ID,
        editSessionId: String? = null,
        trackRoutineTime: Boolean = false,
    ) = ActivityDetailViewModel(
        SavedStateHandle(
            mapOf(
                "activityId" to activityId.value,
                "editSessionId" to editSessionId,
                ARG_TRACK_ROUTINE_TIME to trackRoutineTime,
            ),
        ),
        authRepository,
        observeActivityUseCase,
        getGoalLinksForSourceUseCase,
        getGoalsUseCase,
        getMetricsUseCase,
        getSessionHistoryUseCase,
        getSessionMetricValuesUseCase,
        editActivityUseCase,
        linkActivityToGoalUseCase,
        unlinkActivityFromGoalUseCase,
        completeOccurrenceUseCase,
        editSessionUseCase,
        deleteSessionUseCase,
        getActiveTimerUseCase,
        startTimerUseCase,
        pauseTimerUseCase,
        resumeTimerUseCase,
        stopTimerUseCase,
        cancelTimerUseCase,
        FakeClock(NOW),
    )

    @Test
    fun `history opens only the requested session once`() =
        runTest {
            activityRepository.seed(activity())
            val original = viewModel()
            original.onLogSessionClicked()
            original.onManualEntryDateChanged("2026-11-15")
            original.onConfirmManualEntry()
            val id = (original.state.value as ActivityDetailUiState.Content).sessions.single().id
            val opened = viewModel(editSessionId = id.value)
            assertEquals(id, (opened.state.value as ActivityDetailUiState.Content).editSessionDialog?.sessionId)
            opened.onEditSessionDialogDismissed()
            opened.toggleArchived()
            assertEquals(null, (opened.state.value as ActivityDetailUiState.Content).editSessionDialog)
            val invalid = viewModel(editSessionId = "unknown")
            assertEquals(null, (invalid.state.value as ActivityDetailUiState.Content).editSessionDialog)
        }

    @Test
    fun `an activity that doesn't exist yields NotFound`() =
        runTest {
            val state = viewModel(ActivityId("no-such-activity")).state.value

            assertEquals(ActivityDetailUiState.NotFound, state)
        }

    @Test
    fun `toggling archived flips the flag reactively`() =
        runTest {
            activityRepository.seed(activity())
            val vm = viewModel()

            vm.toggleArchived()

            val state = vm.state.value
            check(state is ActivityDetailUiState.Content)
            assertTrue(state.activity.archived)
        }

    @Test
    fun `logging a manual session writes a real Session through the canonical use case`() =
        runTest {
            activityRepository.seed(activity())
            val vm = viewModel()

            vm.onLogSessionClicked()
            vm.onManualEntryDateChanged("2026-11-15")
            vm.onConfirmManualEntry()

            assertEquals(1, sessionRepository.sessionCount)
            val sessions = sessionRepository.observeForSource(ExecutableKind.ACTIVITY, ACTIVITY_ID.value).first()
            assertEquals(1, sessions.size)
            val state = vm.state.value
            check(state is ActivityDetailUiState.Content)
            assertEquals(false, state.manualEntryDialogVisible)
        }

    @Test
    fun `time-enabled routine action accepts entered minutes without a goal link`() =
        runTest {
            activityRepository.seed(activity())
            metricRepository.seed(DURATION_METRIC)
            val vm = viewModel(trackRoutineTime = true)
            vm.onLogSessionClicked()

            val state = vm.state.value as ActivityDetailUiState.Content
            val input = checkNotNull(state.manualEntryDialog).metricInputs.single()
            assertEquals(DURATION_METRIC.id, input.metricId)
            assertTrue(input.routineDuration)
            vm.onManualEntryMetricValueChanged(DURATION_METRIC.id, "45")
            vm.onConfirmManualEntry()

            vm.onLogSessionClicked()
            vm.onManualEntryMetricValueChanged(DURATION_METRIC.id, "48")
            vm.onConfirmManualEntry()

            val session =
                sessionRepository
                    .observeForSource(
                        ExecutableKind.ACTIVITY,
                        ACTIVITY_ID.value,
                    ).first()
                    .single()
            val values = getSessionMetricValuesUseCase.execute(OWNER, session.id) as AppResult.Success
            assertEquals(48.0, values.value.single().actualValue)
        }

    @Test
    fun `time-enabled routine action saves elapsed minutes from one timer session`() =
        runTest {
            activityRepository.seed(activity())
            metricRepository.seed(DURATION_METRIC)
            val vm = viewModel(trackRoutineTime = true)
            vm.onTimerAction(TimerAction.Start)
            timerClock.advanceTo(NOW + 15.minutes)
            vm.onTimerAction(TimerAction.Stop)
            vm.onTimerAction(TimerAction.Save)

            val session =
                sessionRepository
                    .observeForSource(
                        ExecutableKind.ACTIVITY,
                        ACTIVITY_ID.value,
                    ).first()
                    .single()
            val values = getSessionMetricValuesUseCase.execute(OWNER, session.id) as AppResult.Success
            assertEquals(ExecutionStatus.DONE, session.status)
            assertEquals(15.0, values.value.single().actualValue)
        }

    @Test
    fun `the manual-entry date defaults to today, not blank`() =
        runTest {
            activityRepository.seed(activity())
            val vm = viewModel()

            vm.onLogSessionClicked()

            val dialog = (vm.state.value as ActivityDetailUiState.Content).manualEntryDialog
            check(dialog != null)
            assertEquals("2026-11-15", dialog.date)
        }

    @Test
    fun `a metric value typed while MISSED is selected is never logged`() =
        runTest {
            activityRepository.seed(activity())
            goalRepository.seed(goal())
            linkActivityToGoalUseCase.execute(
                LinkActivityToGoalCommand(
                    userId = OWNER,
                    sourceType = ProgressSourceKind.ACTIVITY,
                    sourceId = ACTIVITY_ID.value,
                    goalId = GOAL_ID,
                    metricId = COUNT_METRIC.id,
                ),
            )
            val vm = viewModel()

            vm.onLogSessionClicked()
            vm.onManualEntryDateChanged("2026-11-15")
            vm.onManualEntryStatusSelected(ExecutionStatus.MISSED)
            vm.onManualEntryMetricValueChanged(COUNT_METRIC.id, "5")
            vm.onConfirmManualEntry()

            val sessionId =
                sessionRepository
                    .observeForSource(ExecutableKind.ACTIVITY, ACTIVITY_ID.value)
                    .first()
                    .single()
                    .id
            val metricValuesResult = getSessionMetricValuesUseCase.execute(OWNER, sessionId)
            check(metricValuesResult is AppResult.Success)
            assertTrue(metricValuesResult.value.isEmpty())
        }

    @Test
    fun `linking to a goal creates a real GoalActivityLink`() =
        runTest {
            activityRepository.seed(activity())
            goalRepository.seed(goal())
            val vm = viewModel()

            vm.onLinkGoalClicked()
            vm.onLinkGoalSelected(GOAL_ID)
            vm.onLinkMetricSelected(COUNT_METRIC.id)
            vm.onConfirmLinkGoal()

            val state = vm.state.value
            check(state is ActivityDetailUiState.Content)
            assertEquals(false, state.linkGoalDialogVisible)
            val linksResult =
                getGoalLinksForSourceUseCase.execute(OWNER, ProgressSourceKind.ACTIVITY, ACTIVITY_ID.value).first()
            check(linksResult is AppResult.Success)
            assertEquals(1, linksResult.value.size)
        }

    @Test
    fun `unlinking a goal requires a confirmation before it actually unlinks`() =
        runTest {
            activityRepository.seed(activity())
            goalRepository.seed(goal())
            val linkResult =
                linkActivityToGoalUseCase.execute(
                    LinkActivityToGoalCommand(
                        userId = OWNER,
                        sourceType = ProgressSourceKind.ACTIVITY,
                        sourceId = ACTIVITY_ID.value,
                        goalId = GOAL_ID,
                        metricId = COUNT_METRIC.id,
                    ),
                )
            check(linkResult is AppResult.Success)
            val vm = viewModel()

            vm.onUnlinkClicked(linkResult.value.id)
            val pending = (vm.state.value as ActivityDetailUiState.Content).unlinkConfirmLinkId
            assertEquals(linkResult.value.id, pending)
            val linksAfterClick =
                getGoalLinksForSourceUseCase.execute(OWNER, ProgressSourceKind.ACTIVITY, ACTIVITY_ID.value).first()
            check(linksAfterClick is AppResult.Success)
            assertEquals(1, linksAfterClick.value.size)

            vm.onConfirmUnlink()

            val linksAfterConfirm =
                getGoalLinksForSourceUseCase.execute(OWNER, ProgressSourceKind.ACTIVITY, ACTIVITY_ID.value).first()
            check(linksAfterConfirm is AppResult.Success)
            assertEquals(0, linksAfterConfirm.value.size)
            assertNull((vm.state.value as ActivityDetailUiState.Content).unlinkConfirmLinkId)
        }

    @Test
    fun `editing a logged session corrects its actual value through the canonical EditSessionUseCase`() =
        runTest {
            activityRepository.seed(activity())
            goalRepository.seed(goal())
            linkActivityToGoalUseCase.execute(
                LinkActivityToGoalCommand(
                    userId = OWNER,
                    sourceType = ProgressSourceKind.ACTIVITY,
                    sourceId = ACTIVITY_ID.value,
                    goalId = GOAL_ID,
                    metricId = COUNT_METRIC.id,
                ),
            )
            val vm = viewModel()
            vm.onLogSessionClicked()
            vm.onManualEntryDateChanged("2026-11-15")
            vm.onManualEntryMetricValueChanged(COUNT_METRIC.id, "10")
            vm.onConfirmManualEntry()
            val sessionId =
                sessionRepository
                    .observeForSource(ExecutableKind.ACTIVITY, ACTIVITY_ID.value)
                    .first()
                    .single()
                    .id

            vm.onEditSessionClicked(sessionId)
            vm.onEditSessionMetricValueChanged(COUNT_METRIC.id, "20")
            vm.onConfirmEditSession()

            val metricValuesResult = getSessionMetricValuesUseCase.execute(OWNER, sessionId)
            check(metricValuesResult is AppResult.Success)
            assertEquals(20.0, metricValuesResult.value.single().actualValue)
            val state = vm.state.value
            check(state is ActivityDetailUiState.Content)
            assertNull(state.editSessionDialog)
        }

    @Test
    fun `deleting a logged session removes it from the observed history`() =
        runTest {
            activityRepository.seed(activity())
            val vm = viewModel()
            vm.onLogSessionClicked()
            vm.onManualEntryDateChanged("2026-11-15")
            vm.onConfirmManualEntry()
            val sessionId =
                sessionRepository
                    .observeForSource(ExecutableKind.ACTIVITY, ACTIVITY_ID.value)
                    .first()
                    .single()
                    .id

            vm.onDeleteSessionClicked(sessionId)
            vm.onConfirmDeleteSession()

            assertTrue(
                sessionRepository
                    .observeForSource(ExecutableKind.ACTIVITY, ACTIVITY_ID.value)
                    .first()
                    .isEmpty(),
            )
        }

    @Test
    fun `starting the Timer surfaces an ActiveTimer reactively`() =
        runTest {
            activityRepository.seed(activity())
            val vm = viewModel()

            vm.onTimerAction(TimerAction.Start)

            val state = vm.state.value
            check(state is ActivityDetailUiState.Content)
            assertEquals(ACTIVITY_ID.value, state.activeTimer?.sourceId)
        }

    @Test
    fun `Stop freezes elapsed time, without creating a completed Session`() =
        runTest {
            activityRepository.seed(activity())
            val vm = viewModel()
            vm.onTimerAction(TimerAction.Start)

            vm.onTimerAction(TimerAction.Stop)

            val state = vm.state.value
            check(state is ActivityDetailUiState.Content)
            assertTrue(state.activeTimer?.isPaused == true)
            assertEquals(1, sessionRepository.sessionCount) // still the one IN_PROGRESS row - no Save yet
        }

    @Test
    fun `Resume un-pauses the Timer after Stop`() =
        runTest {
            activityRepository.seed(activity())
            val vm = viewModel()
            vm.onTimerAction(TimerAction.Start)
            vm.onTimerAction(TimerAction.Stop)

            vm.onTimerAction(TimerAction.Resume)

            val state = vm.state.value
            check(state is ActivityDetailUiState.Content)
            assertEquals(false, state.activeTimer?.isPaused)
        }

    @Test
    fun `Save finalizes the Timer via the canonical completion engine, clearing activeTimer`() =
        runTest {
            activityRepository.seed(activity())
            metricRepository.seed(DURATION_METRIC)
            goalRepository.seed(goal())
            linkActivityToGoalUseCase.execute(
                LinkActivityToGoalCommand(
                    userId = OWNER,
                    sourceType = ProgressSourceKind.ACTIVITY,
                    sourceId = ACTIVITY_ID.value,
                    goalId = GOAL_ID,
                    metricId = DURATION_METRIC.id,
                ),
            )
            val vm = viewModel()
            vm.onTimerAction(TimerAction.Start)
            vm.onTimerAction(TimerAction.Stop)

            vm.onTimerAction(TimerAction.Save)

            val state = vm.state.value
            check(state is ActivityDetailUiState.Content)
            assertNull(state.activeTimer) // DONE now, no longer IN_PROGRESS
            assertEquals(false, state.timerSubmitting)
            val sessions = sessionRepository.observeForSource(ExecutableKind.ACTIVITY, ACTIVITY_ID.value).first()
            assertEquals(ExecutionStatus.DONE, sessions.single().status)
        }

    @Test
    fun `Cancel opens a confirm dialog instead of discarding the Timer immediately`() =
        runTest {
            // DEV-026 review regression (design + user-flow reviewers, HIGH): Cancel discards
            // real elapsed time irreversibly, so it must be confirmed before acting, not fired on
            // the first tap.
            activityRepository.seed(activity())
            val vm = viewModel()
            vm.onTimerAction(TimerAction.Start)

            vm.onTimerAction(TimerAction.Cancel)

            val state = vm.state.value
            check(state is ActivityDetailUiState.Content)
            assertTrue(state.timerCancelConfirmVisible)
            assertEquals(true, state.activeTimer?.sessionId != null) // still running - not yet discarded
        }

    @Test
    fun `confirming the Cancel dialog discards the running Timer, creating no completed Session`() =
        runTest {
            activityRepository.seed(activity())
            val vm = viewModel()
            vm.onTimerAction(TimerAction.Start)
            vm.onTimerAction(TimerAction.Cancel)

            vm.onConfirmCancelTimer()

            val state = vm.state.value
            check(state is ActivityDetailUiState.Content)
            assertNull(state.activeTimer)
            assertFalse(state.timerCancelConfirmVisible)
            val sessions = sessionRepository.observeForSource(ExecutableKind.ACTIVITY, ACTIVITY_ID.value).first()
            assertTrue(sessions.isEmpty()) // tombstoned, not just hidden
        }

    @Test
    fun `dismissing the Cancel dialog leaves the Timer running`() =
        runTest {
            activityRepository.seed(activity())
            val vm = viewModel()
            vm.onTimerAction(TimerAction.Start)
            vm.onTimerAction(TimerAction.Cancel)

            vm.onCancelTimerDialogDismissed()

            val state = vm.state.value
            check(state is ActivityDetailUiState.Content)
            assertFalse(state.timerCancelConfirmVisible)
            assertNotNull(state.activeTimer)
        }

    @Test
    fun `Save without a linked duration metric warns before discarding the elapsed time`() =
        runTest {
            // DEV-026 review regression (user-flow reviewer, CRITICAL; design reviewer, HIGH): no
            // duration_minutes metric is linked to any Goal here, so Save would silently discard
            // the elapsed time - it must warn first instead of saving immediately.
            activityRepository.seed(activity())
            val vm = viewModel()
            vm.onTimerAction(TimerAction.Start)
            vm.onTimerAction(TimerAction.Stop)

            vm.onTimerAction(TimerAction.Save)

            val state = vm.state.value
            check(state is ActivityDetailUiState.Content)
            assertTrue(state.timerSaveWarningVisible)
            assertNotNull(state.activeTimer) // not yet saved
        }

    @Test
    fun `confirming the Save warning finalizes the Timer anyway`() =
        runTest {
            activityRepository.seed(activity())
            val vm = viewModel()
            vm.onTimerAction(TimerAction.Start)
            vm.onTimerAction(TimerAction.Stop)
            vm.onTimerAction(TimerAction.Save)

            vm.onConfirmSaveTimerWarning()

            val state = vm.state.value
            check(state is ActivityDetailUiState.Content)
            assertFalse(state.timerSaveWarningVisible)
            assertNull(state.activeTimer)
            val sessions = sessionRepository.observeForSource(ExecutableKind.ACTIVITY, ACTIVITY_ID.value).first()
            assertEquals(ExecutionStatus.DONE, sessions.single().status)
        }

    @Test
    fun `dismissing the Save warning leaves the Timer paused and unsaved`() =
        runTest {
            activityRepository.seed(activity())
            val vm = viewModel()
            vm.onTimerAction(TimerAction.Start)
            vm.onTimerAction(TimerAction.Stop)
            vm.onTimerAction(TimerAction.Save)

            vm.onSaveTimerWarningDismissed()

            val state = vm.state.value
            check(state is ActivityDetailUiState.Content)
            assertFalse(state.timerSaveWarningVisible)
            assertNotNull(state.activeTimer)
        }

    @Test
    fun `Save with a linked duration metric skips the warning and saves immediately`() =
        runTest {
            activityRepository.seed(activity())
            metricRepository.seed(DURATION_METRIC)
            goalRepository.seed(goal())
            linkActivityToGoalUseCase.execute(
                LinkActivityToGoalCommand(
                    userId = OWNER,
                    sourceType = ProgressSourceKind.ACTIVITY,
                    sourceId = ACTIVITY_ID.value,
                    goalId = GOAL_ID,
                    metricId = DURATION_METRIC.id,
                ),
            )
            val vm = viewModel()
            vm.onTimerAction(TimerAction.Start)
            vm.onTimerAction(TimerAction.Stop)

            vm.onTimerAction(TimerAction.Save)

            val state = vm.state.value
            check(state is ActivityDetailUiState.Content)
            assertFalse(state.timerSaveWarningVisible)
            assertNull(state.activeTimer) // already saved, no warning in the way
        }
}
