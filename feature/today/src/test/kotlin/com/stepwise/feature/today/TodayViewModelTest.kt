package com.stepwise.feature.today

import com.stepwise.core.common.DomainEventBusImpl
import com.stepwise.core.common.FakeClock
import com.stepwise.core.common.FakeIdGenerator
import com.stepwise.core.designsystem.component.StepwiseCheckState
import com.stepwise.core.model.ExecutableKind
import com.stepwise.core.model.ExecutionStatus
import com.stepwise.core.model.Habit
import com.stepwise.core.model.HabitId
import com.stepwise.core.model.MetricId
import com.stepwise.core.model.RecurrencePattern
import com.stepwise.core.model.RecurrenceRule
import com.stepwise.core.model.RecurrenceRuleId
import com.stepwise.core.model.SyncMetadata
import com.stepwise.core.model.Task
import com.stepwise.core.model.TaskId
import com.stepwise.core.model.TaskStatus
import com.stepwise.core.model.TaskStep
import com.stepwise.core.model.UserId
import com.stepwise.domain.fake.DirectCompositionBatchTransaction
import com.stepwise.domain.fake.FakeActivityRepository
import com.stepwise.domain.fake.FakeAuthRepository
import com.stepwise.domain.fake.FakeGoalRepository
import com.stepwise.domain.fake.FakeHabitRepository
import com.stepwise.domain.fake.FakeLifeAreaRepository
import com.stepwise.domain.fake.FakeProjectRepository
import com.stepwise.domain.fake.FakeRecurrenceOccurrenceRepository
import com.stepwise.domain.fake.FakeRecurrenceRuleRepository
import com.stepwise.domain.fake.FakeSessionRepository
import com.stepwise.domain.fake.FakeTaskRepository
import com.stepwise.domain.usecase.CompleteOccurrenceUseCase
import com.stepwise.domain.usecase.CycleAgendaMarkUseCase
import com.stepwise.domain.usecase.DeleteSessionUseCase
import com.stepwise.domain.usecase.EditTaskUseCase
import com.stepwise.domain.usecase.GetTodayAgendaUseCase
import com.stepwise.domain.usecase.MetricResolver
import com.stepwise.domain.usecase.ResolveOccurrencesUseCase
import com.stepwise.domain.usecase.SetTaskStepCheckedUseCase
import com.stepwise.domain.usecase.stableKey
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test

private val TODAY = LocalDate(2026, 11, 15)

// Derived from TODAY, not an independently-chosen literal - DEV-014's own test-fixture pitfall
// (two unrelated NOW/TODAY constants that are supposed to represent the same calendar day, with
// nothing enforcing that relationship) recurred verbatim in this sibling file, confirmed by a
// real CI run that discovered these tests for the first time (DEV-015, missing useJUnitPlatform()
// wiring) and failed 5 of 6 of them with NoSuchElementException/AssertionFailedError.
private val NOW = LocalDateTime(TODAY, LocalTime(12, 0)).toInstant(TimeZone.UTC)
private val OWNER = UserId("owner-1")

private fun task(): Task =
    Task(
        id = TaskId("task-1"),
        userId = OWNER,
        goalId = null,
        projectId = null,
        lifeAreaId = null,
        title = "Read",
        date = TODAY,
        time = null,
        deadline = null,
        durationMinutes = null,
        priority = null,
        reminderId = null,
        metricId = null,
        plannedResult = null,
        goalImpactScore = null,
        archived = false,
        createdAt = NOW,
        sync = SyncMetadata(updatedAt = NOW, version = 1, deletedAt = null),
    )

/** In-memory [TodayOrderStore] - one [TodayOrder] per owner, the same contract the real `:app`-level store keeps. */
private class FakeTodayOrderStore : TodayOrderStore {
    private val orders = mutableMapOf<UserId, MutableStateFlow<TodayOrder?>>()

    override fun observe(owner: UserId): Flow<TodayOrder?> = orders.getOrPut(owner) { MutableStateFlow(null) }

    override fun update(
        owner: UserId,
        order: TodayOrder,
    ) {
        orders.getOrPut(owner) { MutableStateFlow(null) }.value = order
    }
}

class TodayViewModelTest {
    private val taskRepository = FakeTaskRepository()
    private val activityRepository = FakeActivityRepository()
    private val habitRepository = FakeHabitRepository()
    private val ruleRepository = FakeRecurrenceRuleRepository()
    private val occurrenceRepository = FakeRecurrenceOccurrenceRepository()
    private val sessionRepository = FakeSessionRepository()
    private val authRepository = FakeAuthRepository(initialUserId = OWNER)
    private val todayOrderStore = FakeTodayOrderStore()
    private val clock = FakeClock(NOW)
    private val resolveOccurrencesUseCase = ResolveOccurrencesUseCase(ruleRepository, occurrenceRepository)
    private val getTodayAgendaUseCase =
        GetTodayAgendaUseCase(
            taskRepository,
            activityRepository,
            habitRepository,
            ruleRepository,
            sessionRepository,
            resolveOccurrencesUseCase,
            clock,
        )
    private val completeOccurrenceUseCase =
        CompleteOccurrenceUseCase(
            MetricResolver(taskRepository, activityRepository, habitRepository),
            ruleRepository,
            occurrenceRepository,
            sessionRepository,
            taskRepository,
            FakeIdGenerator(),
            clock,
            DomainEventBusImpl(),
        )
    private val cycleAgendaMarkUseCase =
        CycleAgendaMarkUseCase(
            sessionRepository,
            DeleteSessionUseCase(sessionRepository, clock, DomainEventBusImpl()),
            completeOccurrenceUseCase,
            DirectCompositionBatchTransaction,
            DomainEventBusImpl(),
            taskRepository,
            ruleRepository,
        )

    private val setTaskStepCheckedUseCase =
        SetTaskStepCheckedUseCase(
            taskRepository,
            ruleRepository,
            sessionRepository,
            DirectCompositionBatchTransaction,
            completeOccurrenceUseCase,
            FakeClock(NOW),
            DomainEventBusImpl(),
            occurrenceRepository,
            DeleteSessionUseCase(sessionRepository, FakeClock(NOW), DomainEventBusImpl()),
        )

    @BeforeEach
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
    }

    @AfterEach
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun viewModel() =
        TodayViewModel(
            authRepository,
            getTodayAgendaUseCase,
            todayOrderStore,
            completeOccurrenceUseCase,
            cycleAgendaMarkUseCase,
            setTaskStepCheckedUseCase = setTaskStepCheckedUseCase,
            editTaskUseCase =
                EditTaskUseCase(
                    taskRepository,
                    FakeGoalRepository(),
                    FakeProjectRepository(),
                    FakeLifeAreaRepository(),
                    clock,
                    DirectCompositionBatchTransaction,
                    ruleRepository,
                ),
            clock = clock,
        )

    @Test
    fun `tapping an agenda step saves the mark and refreshes the same row`() =
        runTest {
            taskRepository.seed(task().copy(steps = listOf(TaskStep("read", "Read"), TaskStep("notes", "Write notes"))))
            val model = viewModel()
            val initial = (model.state.value as TodayUiState.Content).agenda.items.single()

            model.onChecklistMark(initial, "read", true)

            val after = (model.state.value as TodayUiState.Content).agenda.items.single()
            assertEquals(listOf(true, false), after.checklistSteps.map { it.checked })
            assertEquals(TaskStatus.PARTIAL, after.taskStatus)
        }

    @Test
    fun `rescheduling an overdue action uses the original date for the reschedule record`() =
        runTest {
            val overdueDate = LocalDate(2026, 11, 14)
            taskRepository.seed(task().copy(date = overdueDate))
            val vm = viewModel()
            val overdue = (vm.state.value as TodayUiState.Content).agenda.overdue.single()
            vm.onRescheduleClicked(overdue)
            vm.onRescheduleDismissed()
            assertNull(vm.rescheduleItem.value)
            vm.onRescheduleDateSelected(TODAY)
            assertEquals(
                overdueDate,
                taskRepository
                    .observeAll(OWNER)
                    .first()
                    .single()
                    .date,
            )

            vm.onRescheduleClicked(overdue)
            vm.onRescheduleDateSelected(TODAY)

            val agenda = (vm.state.value as TodayUiState.Content).agenda
            assertTrue(agenda.overdue.isEmpty())
            assertEquals(TODAY, agenda.items.single().date)
            val execution = sessionRepository.observeAll(OWNER).first().single()
            assertEquals(overdueDate, execution.date)
            assertEquals(ExecutionStatus.RESCHEDULED, execution.status)
        }

    @Test
    fun `moving an overdue checklist preserves its checked steps and partial status`() =
        runTest {
            val steps = listOf(TaskStep("read", "Read", checked = true), TaskStep("notes", "Write notes"))
            taskRepository.seed(task().copy(date = LocalDate(2026, 11, 14), steps = steps))
            val vm = viewModel()
            val overdue = (vm.state.value as TodayUiState.Content).agenda.overdue.single()
            vm.onRescheduleClicked(overdue)
            vm.onRescheduleDateSelected(TODAY)

            val agenda = (vm.state.value as TodayUiState.Content).agenda
            assertTrue(agenda.overdue.isEmpty())
            assertEquals(TaskStatus.PARTIAL, agenda.items.single().taskStatus)
            assertEquals(
                steps,
                taskRepository
                    .observeAll(OWNER)
                    .first()
                    .single()
                    .steps,
            )
            assertTrue(sessionRepository.observeAll(OWNER).first().isEmpty())
        }

    @Test
    fun `a signed-in user with a scheduled Task sees it as Content`() =
        runTest {
            taskRepository.seed(task())

            val state = viewModel().state.value

            check(state is TodayUiState.Content)
            assertEquals(1, state.agenda.items.size)
        }

    @Test
    fun `a recorded non-done outcome never gets the green check`() =
        runTest {
            taskRepository.seed(task())
            val state = viewModel().state.value
            check(state is TodayUiState.Content)
            val item =
                state.agenda.items
                    .single()
                    .copy(isCompleted = true)
            assertEquals(StepwiseCheckState.PARTIAL, item.copy(taskStatus = TaskStatus.PARTIAL).checkState())
            assertEquals(StepwiseCheckState.IDLE, item.copy(taskStatus = TaskStatus.NOT_DONE).checkState())
            assertEquals(StepwiseCheckState.DONE, item.copy(taskStatus = TaskStatus.DONE).checkState())
        }

    @Test
    fun `a signed-out user sees SignedOut, not Content or an error`() =
        runTest {
            authRepository.setUserId(null)

            val state = viewModel().state.value

            assertEquals(TodayUiState.SignedOut, state)
        }

    @Test
    fun `quick-done on a one-off Task writes a Session and the agenda reflects it reactively`() =
        runTest {
            taskRepository.seed(task())
            val vm = viewModel()
            val before = vm.state.value
            check(before is TodayUiState.Content)
            val item = before.agenda.items.single()

            vm.onCycleMark(item)

            val after = vm.state.value
            check(after is TodayUiState.Content)
            val completedItem = after.agenda.items.single()
            assertTrue(completedItem.isCompleted)
        }

    @Test
    fun `quick-done on a recurring item completes via the recurring CompletionTarget`() =
        runTest {
            habitRepository.seed(
                Habit(
                    id = HabitId("habit-1"),
                    userId = OWNER,
                    activityId = null,
                    title = "Stretch",
                    targetValue = 1.0,
                    metricId = MetricId("count"),
                    reminderId = null,
                    archived = false,
                    sync = SyncMetadata(updatedAt = NOW, version = 1, deletedAt = null),
                ),
            )
            ruleRepository.seed(
                RecurrenceRule(
                    id = RecurrenceRuleId("rule-1"),
                    userId = OWNER,
                    ownerType = ExecutableKind.HABIT,
                    ownerId = "habit-1",
                    pattern = RecurrencePattern.Daily,
                    time = null,
                    startsOn = TODAY,
                    endsOn = null,
                    sync = SyncMetadata(updatedAt = NOW, version = 1, deletedAt = null),
                ),
            )
            val vm = viewModel()
            val before = vm.state.value
            check(before is TodayUiState.Content)
            val item = before.agenda.items.single()

            vm.onCycleMark(item)

            val after = vm.state.value
            check(after is TodayUiState.Content)
            val completedItem = after.agenda.items.single()
            assertTrue(completedItem.isCompleted)
        }

    @Test
    fun `a completion that fails ownership verification emits a CompletionFailed event`() =
        // Not the bare runTest { } every other test here uses: runTest's own default dispatcher
        // (StandardTestDispatcher) only QUEUES a bare launch { } rather than running it, unlike
        // viewModelScope's (Dispatchers.Main, overridden to UnconfinedTestDispatcher in setUp) -
        // runCurrent() right after starting the collector job below did not fix this (confirmed
        // by a real CI run still losing the emission identically), so the test body itself now
        // runs on an UnconfinedTestDispatcher too, matching viewModelScope's eager semantics
        // exactly rather than trying to interleave two different dispatchers' scheduling models.
        runTest(UnconfinedTestDispatcher()) {
            taskRepository.seed(task())
            val vm = viewModel()
            val before = vm.state.value
            check(before is TodayUiState.Content)
            // A TodayItem pointing at a Task that doesn't exist - MetricResolver's own
            // ownership check rejects it, exercising the failure path onCycleMark used to discard
            // entirely (DEV-015 review, user-flow reviewer, HIGH).
            val existingItem = before.agenda.items.single()
            val missingTaskItem = existingItem.copy(sourceId = "no-such-task")

            var receivedEvent: TodayEvent? = null
            val job = launch { receivedEvent = vm.events.first() }
            vm.onCycleMark(missingTaskItem)

            assertEquals(TodayEvent.CompletionFailed, receivedEvent)
            job.cancel()
        }

    @Test
    fun `uncomplete then quick-done again does not get stuck on a stale tombstone`() =
        runTest {
            // ERR-004 (`ERROR_REGISTER.md`): without `CompleteOccurrenceUseCase.executeWithoutEvent`'s
            // `restoreUndone` default change, the second `onCycleMark` below would silently fail to
            // clear the tombstone `onCycleMark` left, and the item would look stuck as not-done.
            taskRepository.seed(task())
            val vm = viewModel()
            val before = vm.state.value
            check(before is TodayUiState.Content)
            val item = before.agenda.items.single()

            vm.onCycleMark(item)
            val afterDone = vm.state.value
            check(afterDone is TodayUiState.Content)
            val doneItem = afterDone.agenda.items.single()
            assertTrue(doneItem.isCompleted)

            vm.onCycleMark(doneItem)
            val partial = (vm.state.value as TodayUiState.Content).agenda
            assertEquals(TaskStatus.PARTIAL, partial.items.single().taskStatus)
            assertEquals(0, partial.completedCount)
            vm.onCycleMark(partial.items.single())
            val afterUndo = vm.state.value
            check(afterUndo is TodayUiState.Content)
            val undoneItem = afterUndo.agenda.items.single()
            assertFalse(undoneItem.isCompleted)

            vm.onCycleMark(undoneItem)
            val afterRedo = vm.state.value
            check(afterRedo is TodayUiState.Content)
            assertTrue(
                afterRedo.agenda.items
                    .single()
                    .isCompleted,
            )
            assertEquals(1, sessionRepository.sessionCount)
        }

    @Test
    fun `quick-done does not write a Session twice for one tap`() =
        runTest {
            taskRepository.seed(task())
            val vm = viewModel()
            val before = vm.state.value
            check(before is TodayUiState.Content)
            val item = before.agenda.items.single()

            vm.onCycleMark(item)

            assertEquals(1, sessionRepository.sessionCount)
        }

    @Test
    fun `onToggleEditOrder flips isEditingOrder`() =
        runTest {
            val vm = viewModel()
            assertFalse(vm.isEditingOrder.value)

            vm.onToggleEditOrder()
            assertTrue(vm.isEditingOrder.value)

            vm.onToggleEditOrder()
            assertFalse(vm.isEditingOrder.value)
        }

    @Test
    fun `moving an item up swaps it with its visible predecessor and persists for today`() =
        runTest {
            taskRepository.seed(task())
            taskRepository.seed(task().copy(id = TaskId("task-2"), title = "Write"))
            val vm = viewModel()
            val before = (vm.state.value as TodayUiState.Content).agenda.items
            assertEquals(listOf("Read", "Write"), before.map { it.title })

            vm.onMoveItemUp(before[1], before)

            val after = (vm.state.value as TodayUiState.Content).agenda.items
            assertEquals(listOf("Write", "Read"), after.map { it.title })
        }

    @Test
    fun `moving the first item up is a no-op`() =
        runTest {
            taskRepository.seed(task())
            taskRepository.seed(task().copy(id = TaskId("task-2"), title = "Write"))
            val vm = viewModel()
            val items = (vm.state.value as TodayUiState.Content).agenda.items

            vm.onMoveItemUp(items[0], items)

            val after = (vm.state.value as TodayUiState.Content).agenda.items
            assertEquals(listOf("Read", "Write"), after.map { it.title })
        }

    @Test
    fun `moving an item down swaps it with its visible successor and persists for today`() =
        runTest {
            taskRepository.seed(task())
            taskRepository.seed(task().copy(id = TaskId("task-2"), title = "Write"))
            val vm = viewModel()
            val before = (vm.state.value as TodayUiState.Content).agenda.items
            assertEquals(listOf("Read", "Write"), before.map { it.title })

            vm.onMoveItemDown(before[0], before)

            val after = (vm.state.value as TodayUiState.Content).agenda.items
            assertEquals(listOf("Write", "Read"), after.map { it.title })
        }

    @Test
    fun `moving the last item down is a no-op`() =
        runTest {
            taskRepository.seed(task())
            taskRepository.seed(task().copy(id = TaskId("task-2"), title = "Write"))
            val vm = viewModel()
            val items = (vm.state.value as TodayUiState.Content).agenda.items

            vm.onMoveItemDown(items[1], items)

            val after = (vm.state.value as TodayUiState.Content).agenda.items
            assertEquals(listOf("Read", "Write"), after.map { it.title })
        }

    @Test
    fun `moving an item not present in visibleItems is a no-op`() =
        runTest {
            taskRepository.seed(task())
            taskRepository.seed(task().copy(id = TaskId("task-2"), title = "Write"))
            val vm = viewModel()
            val items = (vm.state.value as TodayUiState.Content).agenda.items
            val notVisible = items[0].copy(sourceId = "task-unknown")

            vm.onMoveItemUp(notVisible, items)

            val after = (vm.state.value as TodayUiState.Content).agenda.items
            assertEquals(listOf("Read", "Write"), after.map { it.title })
        }

    @Test
    fun `a manual order survives a reactive agenda recompute, unaffected by focus or counts`() =
        runTest {
            taskRepository.seed(task())
            taskRepository.seed(task().copy(id = TaskId("task-2"), title = "Write"))
            val vm = viewModel()
            val before = (vm.state.value as TodayUiState.Content).agenda.items
            vm.onMoveItemUp(before[1], before)
            val reordered = (vm.state.value as TodayUiState.Content).agenda

            vm.onCycleMark(reordered.items[1])

            val after = (vm.state.value as TodayUiState.Content).agenda
            assertEquals(listOf("Write", "Read"), after.items.map { it.title })
            assertTrue(after.items[1].isCompleted)
            assertEquals(1, after.completedCount)
            assertEquals(2, after.totalCount)
            assertEquals("Write", after.focus?.title)
        }

    @Test
    fun `a manual order saved for a different day is ignored`() =
        runTest {
            taskRepository.seed(task())
            taskRepository.seed(task().copy(id = TaskId("task-2"), title = "Write"))
            todayOrderStore.update(OWNER, TodayOrder(LocalDate(2026, 11, 14), listOf("stale-key")))

            val items = (viewModel().state.value as TodayUiState.Content).agenda.items

            assertEquals(listOf("Read", "Write"), items.map { it.title })
        }

    @Test
    fun `an item added after the order was saved is appended at the end`() =
        runTest {
            taskRepository.seed(task())
            val vm = viewModel()
            val savedOrder = (vm.state.value as TodayUiState.Content).agenda.items.single()
            todayOrderStore.update(OWNER, TodayOrder(TODAY, listOf(savedOrder.stableKey())))

            taskRepository.seed(task().copy(id = TaskId("task-2"), title = "Write"))

            val after = (vm.state.value as TodayUiState.Content).agenda.items
            assertEquals(listOf("Read", "Write"), after.map { it.title })
        }
}
