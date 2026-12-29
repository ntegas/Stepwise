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
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.minus
import kotlinx.datetime.plus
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
    private val modes = mutableMapOf<UserId, MutableStateFlow<TodayOrderMode>>()

    override fun observe(owner: UserId): Flow<TodayOrder?> = orders.getOrPut(owner) { MutableStateFlow(null) }

    override fun update(
        owner: UserId,
        order: TodayOrder,
    ) {
        orders.getOrPut(owner) { MutableStateFlow(null) }.value = order
    }

    override fun observeMode(owner: UserId): Flow<TodayOrderMode> =
        modes.getOrPut(owner) { MutableStateFlow(TodayOrderMode.MANUAL) }

    override fun setMode(
        owner: UserId,
        mode: TodayOrderMode,
    ) {
        modes.getOrPut(owner) { MutableStateFlow(TodayOrderMode.MANUAL) }.value = mode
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

            vm.onMoveItem(before[1], before, MoveDirection.UP)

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

            vm.onMoveItem(items[0], items, MoveDirection.UP)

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

            vm.onMoveItem(before[0], before, MoveDirection.DOWN)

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

            vm.onMoveItem(items[1], items, MoveDirection.DOWN)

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

            vm.onMoveItem(notVisible, items, MoveDirection.UP)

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
            vm.onMoveItem(before[1], before, MoveDirection.UP)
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
    fun `two Down taps that land before recomposition both apply, not just the first`() =
        runTest {
            // Both calls below pass the identical pre-first-tap snapshot - exactly what
            // TodayScreen's visibleItems closure would still be if a second rapid tap landed
            // before Compose recomposed with the first tap's own result. Before the fix, moveItem
            // recomputed straight from that snapshot every time, so the second call repeated the
            // first call's exact swap instead of building on it.
            taskRepository.seed(task())
            taskRepository.seed(task().copy(id = TaskId("task-2"), title = "Write"))
            taskRepository.seed(task().copy(id = TaskId("task-3"), title = "Jump"))
            val vm = viewModel()
            val snapshot = (vm.state.value as TodayUiState.Content).agenda.items
            // No goalImpactScore on any of these, so GetTodayAgendaUseCase's own tiebreaker
            // (title, ascending) decides the unordered starting point - not seed order.
            assertEquals(listOf("Jump", "Read", "Write"), snapshot.map { it.title })
            val jump = snapshot[0]

            vm.onMoveItem(jump, snapshot, MoveDirection.DOWN)
            vm.onMoveItem(jump, snapshot, MoveDirection.DOWN)

            val after = (vm.state.value as TodayUiState.Content).agenda.items
            assertEquals(listOf("Read", "Write", "Jump"), after.map { it.title })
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

    @Test
    fun `orderMode defaults to Manual for a signed-in user`() =
        runTest {
            val vm = viewModel()

            assertEquals(TodayOrderMode.MANUAL, vm.orderMode.value)
        }

    @Test
    fun `By time sorts timed items ascending, keeping untimed items in their manual order`() =
        runTest {
            // GetTodayAgendaUseCase's own automatic tiebreaker already sorts by time before
            // title, so a manual order that deliberately contradicts time is the only way to
            // show By time doing something distinct from what a brand-new day would show anyway.
            taskRepository.seed(task().copy(title = "Alpha", time = LocalTime(14, 0)))
            taskRepository.seed(task().copy(id = TaskId("task-2"), title = "Beta", time = LocalTime(9, 0)))
            taskRepository.seed(task().copy(id = TaskId("task-3"), title = "Gamma"))
            val vm = viewModel()
            val byTitle = (vm.state.value as TodayUiState.Content).agenda.items.associateBy { it.title }
            val scrambled = listOf("Gamma", "Alpha", "Beta").map { byTitle.getValue(it).stableKey() }
            todayOrderStore.update(OWNER, TodayOrder(TODAY, scrambled))

            val before = (vm.state.value as TodayUiState.Content).agenda.items
            assertEquals(listOf("Gamma", "Alpha", "Beta"), before.map { it.title })

            vm.onOrderModeSelected(TodayOrderMode.BY_TIME)

            assertEquals(TodayOrderMode.BY_TIME, vm.orderMode.value)
            val afterByTime = (vm.state.value as TodayUiState.Content).agenda.items
            assertEquals(listOf("Beta", "Alpha", "Gamma"), afterByTime.map { it.title })

            vm.onOrderModeSelected(TodayOrderMode.MANUAL)
            val restored = (vm.state.value as TodayUiState.Content).agenda.items
            assertEquals(listOf("Gamma", "Alpha", "Beta"), restored.map { it.title })
        }

    @Test
    fun `switching back to Manual restores the saved manual order, unaffected by viewing By time`() =
        runTest {
            taskRepository.seed(task().copy(title = "Zete", time = LocalTime(14, 0)))
            taskRepository.seed(task().copy(id = TaskId("task-2"), title = "Alpha", time = LocalTime(9, 0)))
            val vm = viewModel()
            val initial = (vm.state.value as TodayUiState.Content).agenda.items
            assertEquals(listOf("Alpha", "Zete"), initial.map { it.title })

            vm.onMoveItem(initial[1], initial, MoveDirection.UP)
            val manual = (vm.state.value as TodayUiState.Content).agenda.items
            assertEquals(listOf("Zete", "Alpha"), manual.map { it.title })

            vm.onOrderModeSelected(TodayOrderMode.BY_TIME)
            assertEquals(
                listOf("Alpha", "Zete"),
                (vm.state.value as TodayUiState.Content).agenda.items.map { it.title },
            )

            vm.onOrderModeSelected(TodayOrderMode.MANUAL)
            val restored = (vm.state.value as TodayUiState.Content).agenda.items
            assertEquals(listOf("Zete", "Alpha"), restored.map { it.title })
        }

    @Test
    fun `onDragReordered persists the full final arrangement in one write`() =
        runTest {
            taskRepository.seed(task())
            taskRepository.seed(task().copy(id = TaskId("task-2"), title = "Write"))
            taskRepository.seed(task().copy(id = TaskId("task-3"), title = "Jump"))
            val vm = viewModel()
            val before = (vm.state.value as TodayUiState.Content).agenda.items
            assertEquals(listOf("Jump", "Read", "Write"), before.map { it.title })

            // A drag can cross several positions in one continuous gesture - unlike onMoveItem's
            // ±1 swap, onDragReordered commits the whole finished arrangement at once.
            vm.onDragReordered(listOf(before[1], before[2], before[0]))

            val after = (vm.state.value as TodayUiState.Content).agenda.items
            assertEquals(listOf("Read", "Write", "Jump"), after.map { it.title })
        }

    @Test
    fun `onNextDay shows that day's own item, not today's`() =
        runTest {
            val tomorrow = TODAY.plus(DatePeriod(days = 1))
            taskRepository.seed(task())
            taskRepository.seed(task().copy(id = TaskId("task-2"), title = "Tomorrow", date = tomorrow))
            val vm = viewModel()

            vm.onNextDay()

            assertEquals(tomorrow, vm.viewedDate.value)
            val items = (vm.state.value as TodayUiState.Content).agenda.items
            assertEquals(listOf("Tomorrow"), items.map { it.title })
        }

    @Test
    fun `onPreviousDay then onJumpToToday returns to today's own agenda`() =
        runTest {
            taskRepository.seed(task())
            val vm = viewModel()

            vm.onPreviousDay()
            assertEquals(TODAY.minus(DatePeriod(days = 1)), vm.viewedDate.value)
            assertTrue((vm.state.value as TodayUiState.Content).agenda.items.isEmpty())

            vm.onJumpToToday()

            assertEquals(TODAY, vm.viewedDate.value)
            assertEquals(listOf("Read"), (vm.state.value as TodayUiState.Content).agenda.items.map { it.title })
        }

    @Test
    fun `onDateSelected jumps straight to an arbitrary date`() =
        runTest {
            val farFuture = TODAY.plus(DatePeriod(days = 10))
            taskRepository.seed(task().copy(date = farFuture))
            val vm = viewModel()

            vm.onDateSelected(farFuture)

            assertEquals(farFuture, vm.viewedDate.value)
            assertEquals(listOf("Read"), (vm.state.value as TodayUiState.Content).agenda.items.map { it.title })
        }

    @Test
    fun `onToggleEditOrder is a no-op while browsing a non-today date`() =
        runTest {
            taskRepository.seed(task())
            taskRepository.seed(task().copy(id = TaskId("task-2"), title = "Write"))
            val vm = viewModel()
            vm.onNextDay()

            vm.onToggleEditOrder()

            assertFalse(vm.isEditingOrder.value)
        }

    @Test
    fun `navigating away from today while editing order turns editing off`() =
        runTest {
            taskRepository.seed(task())
            taskRepository.seed(task().copy(id = TaskId("task-2"), title = "Write"))
            val vm = viewModel()
            vm.onToggleEditOrder()
            assertTrue(vm.isEditingOrder.value)

            vm.onNextDay()

            assertFalse(vm.isEditingOrder.value)
        }

    @Test
    fun `an overdue Task from yesterday does not leak into tomorrow's browsed agenda`() =
        runTest {
            // Mirrors GetTodayAgendaUseCaseTest's own domain-level coverage of the same rule -
            // this is the ViewModel-level confirmation that onNextDay's real wiring preserves it.
            taskRepository.seed(task().copy(date = TODAY.minus(DatePeriod(days = 1))))
            val vm = viewModel()
            assertEquals(1, (vm.state.value as TodayUiState.Content).agenda.overdue.size)

            vm.onNextDay()

            val viewedAgenda = (vm.state.value as TodayUiState.Content).agenda
            assertTrue(viewedAgenda.overdue.isEmpty())
            assertTrue(viewedAgenda.items.isEmpty())
        }

    @Test
    fun `onResumed advances viewedDate across a midnight rollover when still tracking today`() =
        runTest {
            // A screen left alive in the background across midnight (ordinary ViewModel
            // retention, no process death) must self-heal onResumed, not keep showing
            // yesterday's agenda until an explicit "jump to today" tap.
            taskRepository.seed(task())
            val vm = viewModel()
            assertEquals(TODAY, vm.viewedDate.value)

            val nextDay = TODAY.plus(DatePeriod(days = 1))
            clock.advanceTo(LocalDateTime(nextDay, LocalTime(12, 0)).toInstant(TimeZone.UTC))
            vm.onResumed()

            assertEquals(nextDay, vm.viewedDate.value)
        }

    @Test
    fun `onResumed does not override an explicit browse away from today`() =
        runTest {
            taskRepository.seed(task())
            val vm = viewModel()
            vm.onNextDay()
            val browsedDate = TODAY.plus(DatePeriod(days = 1))
            assertEquals(browsedDate, vm.viewedDate.value)

            // The real device date rolls forward twice more while the user is still deliberately
            // looking at their own explicitly-chosen day - onResumed must never clobber that.
            clock.advanceTo(LocalDateTime(TODAY.plus(DatePeriod(days = 2)), LocalTime(12, 0)).toInstant(TimeZone.UTC))
            vm.onResumed()

            assertEquals(browsedDate, vm.viewedDate.value)
        }

    @Test
    fun `an Up tap right after a drag builds on the drag's own result, not a stale snapshot`() =
        runTest {
            taskRepository.seed(task())
            taskRepository.seed(task().copy(id = TaskId("task-2"), title = "Write"))
            taskRepository.seed(task().copy(id = TaskId("task-3"), title = "Jump"))
            val vm = viewModel()
            val before = (vm.state.value as TodayUiState.Content).agenda.items
            assertEquals(listOf("Jump", "Read", "Write"), before.map { it.title })

            vm.onDragReordered(listOf(before[1], before[2], before[0]))
            val afterDrag = (vm.state.value as TodayUiState.Content).agenda.items
            assertEquals(listOf("Read", "Write", "Jump"), afterDrag.map { it.title })

            // onMoveItem is called with the same pre-drag `before` snapshot a real caller's
            // closure could still hold - it must still read the drag's own committed order.
            vm.onMoveItem(before[0], before, MoveDirection.UP)

            val after = (vm.state.value as TodayUiState.Content).agenda.items
            assertEquals(listOf("Read", "Jump", "Write"), after.map { it.title })
        }
}
