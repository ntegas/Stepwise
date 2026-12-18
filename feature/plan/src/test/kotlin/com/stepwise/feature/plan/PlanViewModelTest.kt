package com.stepwise.feature.plan

import androidx.lifecycle.SavedStateHandle
import com.stepwise.core.common.AppResult
import com.stepwise.core.common.DomainEventBusImpl
import com.stepwise.core.common.FakeClock
import com.stepwise.core.common.FakeIdGenerator
import com.stepwise.core.model.ExecutableKind
import com.stepwise.core.model.ExecutionStatus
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
import com.stepwise.domain.usecase.CompleteOccurrenceCommand
import com.stepwise.domain.usecase.CompleteOccurrenceUseCase
import com.stepwise.domain.usecase.CompletionTarget
import com.stepwise.domain.usecase.CycleAgendaMarkUseCase
import com.stepwise.domain.usecase.DeleteSessionUseCase
import com.stepwise.domain.usecase.EditTaskUseCase
import com.stepwise.domain.usecase.GetPlanRangeUseCase
import com.stepwise.domain.usecase.GetTaskInboxUseCase
import com.stepwise.domain.usecase.MetricResolver
import com.stepwise.domain.usecase.ResolveOccurrencesUseCase
import com.stepwise.domain.usecase.SetTaskStepCheckedUseCase
import com.stepwise.domain.usecase.ShiftFutureOccurrencesUseCase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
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
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test

// A Sunday - deliberately not a Monday, so a wrong day-of-week-to-Monday calculation would be
// caught by the "today's own Task appears in the initial week" test below.
private val TODAY = LocalDate(2026, 11, 15)
private val MONDAY_OF_TODAY = LocalDate(2026, 11, 9)
private val NOW = LocalDateTime(2026, 11, 15, 12, 0).toInstant(TimeZone.UTC)
private val OWNER = UserId("owner-1")
private val SYNC = SyncMetadata(updatedAt = NOW, version = 1, deletedAt = null)

private fun task(date: LocalDate): Task =
    Task(
        id = TaskId("task-1"),
        userId = OWNER,
        goalId = null,
        projectId = null,
        lifeAreaId = null,
        title = "Read",
        date = date,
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
        sync = SYNC,
    )

class PlanViewModelTest {
    private val taskRepository = FakeTaskRepository()
    private val activityRepository = FakeActivityRepository()
    private val habitRepository = FakeHabitRepository()
    private val ruleRepository = FakeRecurrenceRuleRepository()
    private val occurrenceRepository = FakeRecurrenceOccurrenceRepository()
    private val sessionRepository = FakeSessionRepository()
    private val authRepository = FakeAuthRepository(initialUserId = OWNER)
    private val resolveOccurrencesUseCase = ResolveOccurrencesUseCase(ruleRepository, occurrenceRepository)
    private val getPlanRangeUseCase =
        GetPlanRangeUseCase(
            taskRepository,
            activityRepository,
            habitRepository,
            ruleRepository,
            sessionRepository,
            resolveOccurrencesUseCase,
        )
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
    private val shiftFutureOccurrencesUseCase =
        ShiftFutureOccurrencesUseCase(
            ruleRepository,
            FakeIdGenerator(),
            FakeClock(NOW),
            DirectCompositionBatchTransaction,
        )
    private val cycleAgendaMarkUseCase =
        CycleAgendaMarkUseCase(
            sessionRepository,
            DeleteSessionUseCase(sessionRepository, FakeClock(NOW), DomainEventBusImpl()),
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

    private fun viewModel(handle: SavedStateHandle = SavedStateHandle()) =
        PlanViewModel(
            authRepository,
            getPlanRangeUseCase,
            completeOccurrenceUseCase,
            FakeClock(NOW),
            EditTaskUseCase(
                taskRepository,
                FakeGoalRepository(),
                FakeProjectRepository(),
                FakeLifeAreaRepository(),
                FakeClock(NOW),
                DirectCompositionBatchTransaction,
                ruleRepository,
            ),
            shiftFutureOccurrencesUseCase,
            cycleAgendaMarkUseCase,
            setTaskStepCheckedUseCase,
            handle,
        )

    @Test
    fun `weekly review opens next week once and keeps later navigation across restoration`() =
        runTest {
            val handle = SavedStateHandle()
            val vm = viewModel(handle)
            vm.onNextWeek(onlyIfFresh = true)
            vm.onNextWeek(onlyIfFresh = true)
            val next = (vm.state.value as PlanUiState.Content).window
            assertEquals(LocalDate(2026, 11, 16), next.range.start)
            assertEquals(LocalDate(2026, 11, 22), next.range.endInclusive)

            vm.onPreviousWeek()
            vm.onNextWeek(onlyIfFresh = true)
            assertEquals(MONDAY_OF_TODAY, (vm.state.value as PlanUiState.Content).window.range.start)
            val chosen = PlanWindow(LocalDate(2027, 1, 2), PlanPeriod.DAY)
            vm.selectWindow(chosen)
            val restored = viewModel(handle)
            restored.onNextWeek(onlyIfFresh = true)
            assertEquals(chosen, (restored.state.value as PlanUiState.Content).window)
        }

    @Test
    fun `month loads leap February and shows only the selected date with its original task`() =
        runTest {
            val leapDay = LocalDate(2028, 2, 29)
            taskRepository.seed(task(leapDay))
            val vm = viewModel()
            vm.selectWindow(PlanWindow(LocalDate(2028, 1, 31), PlanPeriod.MONTH))
            vm.onNextWeek()
            val month = vm.state.value as PlanUiState.Content
            assertEquals(29, month.agenda.days.size)
            assertEquals(leapDay, month.displayedDays.single().date)
            assertEquals(
                "task-1",
                month.displayedDays
                    .single()
                    .items
                    .single()
                    .sourceId,
            )
            vm.selectWindow(PlanWindow(leapDay, PlanPeriod.DAY))
            vm.onNextWeek()
            assertEquals(
                LocalDate(2028, 3, 1),
                (vm.state.value as PlanUiState.Content)
                    .agenda.days
                    .single()
                    .date,
            )
        }

    @Test
    fun `year switches across December and requests no individual routine rows`() =
        runTest {
            val vm = viewModel()
            vm.selectWindow(PlanWindow(LocalDate(2027, 12, 31), PlanPeriod.YEAR))
            vm.onNextWeek()
            val year = vm.state.value as PlanUiState.Content
            assertEquals(366, year.agenda.days.size)
            assertEquals(LocalDate(2028, 1, 1), year.agenda.range.start)
            assertEquals(LocalDate(2028, 12, 31), year.agenda.range.endInclusive)
            assertEquals(0, year.displayedDays.size)
        }

    @Test
    fun `a signed-out user sees SignedOut, not Content or an error`() =
        runTest {
            authRepository.setUserId(null)

            val state = viewModel().state.value

            assertEquals(PlanUiState.SignedOut, state)
        }

    @Test
    fun `the initial week starts on the Monday of today's own date`() =
        runTest {
            taskRepository.seed(task(TODAY))

            val state = viewModel().state.value

            check(state is PlanUiState.Content)
            assertEquals(MONDAY_OF_TODAY, state.agenda.range.start)
            val today = state.agenda.days.single { it.date == TODAY }
            assertEquals(1, today.items.size)
        }

    @Test
    fun `onNextWeek then onPreviousWeek returns to the original week`() =
        runTest {
            val vm = viewModel()
            val originalStart = (vm.state.value as PlanUiState.Content).agenda.range.start

            vm.onNextWeek()
            val afterNext = (vm.state.value as PlanUiState.Content).agenda.range.start

            vm.onPreviousWeek()
            val afterPrevious = (vm.state.value as PlanUiState.Content).agenda.range.start

            assertEquals(originalStart.toEpochDays() + 7, afterNext.toEpochDays())
            assertEquals(originalStart, afterPrevious)
        }

    @Test
    fun `rescheduling a one-off Task moves it to the new date and clears the dialog target`() =
        runTest {
            val seeded = task(TODAY)
            taskRepository.seed(seeded)
            val vm = viewModel()
            val day = (vm.state.value as PlanUiState.Content).agenda.days.single { it.date == TODAY }
            val item = day.items.single()
            vm.onRescheduleClicked(item)
            check((vm.state.value as PlanUiState.Content).rescheduleTarget != null)

            vm.onRescheduleDateSelected(TODAY.plusDays(2), RescheduleScope.ONLY_THIS)

            val state = vm.state.value
            check(state is PlanUiState.Content)
            assertNull(state.rescheduleTarget)
            val updated = taskRepository.getById(TaskId("task-1"))
            check(updated is com.stepwise.core.common.AppResult.Success)
            assertEquals(TODAY.plusDays(2), updated.value?.date)
        }

    @Test
    fun `onJumpToToday returns to the week containing today after navigating several weeks away`() =
        runTest {
            val vm = viewModel()
            val originalStart = (vm.state.value as PlanUiState.Content).agenda.range.start

            vm.onNextWeek()
            vm.onNextWeek()
            vm.onNextWeek()

            vm.onJumpToToday()

            val state = vm.state.value
            check(state is PlanUiState.Content)
            assertEquals(originalStart, state.agenda.range.start)
        }

    @Test
    fun `rescheduling a recurring item's occurrence records isRecurring, unlike a one-off Task`() =
        runTest {
            taskRepository.seed(task(TODAY).copy(id = TaskId("recurring-task"), date = null))
            ruleRepository.seed(
                RecurrenceRule(
                    id = RecurrenceRuleId("rule-1"),
                    userId = OWNER,
                    ownerType = ExecutableKind.TASK,
                    ownerId = "recurring-task",
                    pattern = RecurrencePattern.Daily,
                    time = null,
                    startsOn = MONDAY_OF_TODAY,
                    endsOn = null,
                    sync = SYNC,
                ),
            )
            val vm = viewModel()
            val day = (vm.state.value as PlanUiState.Content).agenda.days.single { it.date == TODAY }
            val recurringItem = day.items.single()

            vm.onRescheduleClicked(recurringItem)

            val target = (vm.state.value as PlanUiState.Content).rescheduleTarget
            check(target != null)
            assertEquals(true, target.isRecurring)
        }

    @Test
    fun `moving a partial checklist out and back preserves marks and writes no execution`() =
        runTest {
            val steps = listOf(TaskStep("milk", "Milk", checked = true), TaskStep("bread", "Bread"))
            val source = task(TODAY).copy(steps = steps)
            taskRepository.seed(source)
            val vm = viewModel()

            vm.onRescheduleClicked(vm.itemOn(TODAY))
            vm.onRescheduleDateSelected(TODAY.plusDays(-1), RescheduleScope.ONLY_THIS)
            assertEquals(TaskStatus.PARTIAL, vm.itemOn(TODAY.plusDays(-1)).taskStatus)
            vm.onRescheduleClicked(vm.itemOn(TODAY.plusDays(-1)))
            vm.onRescheduleDateSelected(TODAY, RescheduleScope.ONLY_THIS)

            assertEquals(TaskStatus.PARTIAL, vm.itemOn(TODAY).taskStatus)
            assertEquals(
                steps,
                taskRepository
                    .observeAll(OWNER)
                    .first()
                    .single()
                    .steps,
            )
            assertEquals(emptyList<Any>(), sessionRepository.observeAll(OWNER).first())
        }

    @Test
    fun `moving a completed checklist keeps its original execution date and done status`() =
        runTest {
            val source =
                task(TODAY).copy(
                    steps = listOf(TaskStep("milk", "Milk", checked = true)),
                    checklistCompletedOn = TODAY,
                )
            taskRepository.seed(source)
            val target = CompletionTarget.OneOff(ExecutableKind.TASK, source.id.value, TODAY)
            val saved =
                completeOccurrenceUseCase.execute(
                    CompleteOccurrenceCommand(OWNER, target, ExecutionStatus.DONE),
                )
            check(saved is AppResult.Success)
            val vm = viewModel()

            vm.onRescheduleClicked(vm.itemOn(TODAY))
            vm.onRescheduleDateSelected(TODAY.plusDays(-1), RescheduleScope.ONLY_THIS)

            assertEquals(TaskStatus.DONE, vm.itemOn(TODAY.plusDays(-1)).taskStatus)
            assertEquals(saved.value, sessionRepository.observeAll(OWNER).first().single())
            assertEquals(
                source.steps,
                taskRepository
                    .observeAll(OWNER)
                    .first()
                    .single()
                    .steps,
            )
        }

    @Test
    fun `rescheduling THIS_AND_FUTURE splits the rule, preserving the past occurrence`() =
        runTest {
            taskRepository.seed(task(TODAY).copy(id = TaskId("recurring-task"), date = null))
            ruleRepository.seed(
                RecurrenceRule(
                    id = RecurrenceRuleId("rule-1"),
                    userId = OWNER,
                    ownerType = ExecutableKind.TASK,
                    ownerId = "recurring-task",
                    pattern = RecurrencePattern.Daily,
                    time = null,
                    startsOn = MONDAY_OF_TODAY,
                    endsOn = null,
                    sync = SYNC,
                ),
            )
            val vm = viewModel()
            val recurringItem = vm.itemOn(TODAY)

            vm.onRescheduleClicked(recurringItem)
            vm.onRescheduleDateSelected(TODAY.plusDays(3), RescheduleScope.THIS_AND_FUTURE)

            assertNull((vm.state.value as PlanUiState.Content).rescheduleTarget)
            val rules =
                ruleRepository
                    .observeForOwner(ExecutableKind.TASK, "recurring-task")
                    .first()
                    .sortedBy { it.startsOn }
            assertEquals(2, rules.size)
            assertEquals(MONDAY_OF_TODAY, rules[0].startsOn)
            assertEquals(TODAY.plusDays(-1), rules[0].endsOn)
            assertEquals(TODAY.plusDays(3), rules[1].startsOn)
            assertNull(rules[1].endsOn)
            assertEquals(RecurrencePattern.Daily, rules[1].pattern)
        }

    @Test
    fun `rescheduling THIS_AND_FUTURE on a Monthly rule fails and leaves the rule untouched`() =
        // Same dispatcher mismatch TodayViewModelTest's own "ownership verification" test already
        // hit and fixed: a bare runTest { } queues `launch { }` on StandardTestDispatcher, which
        // never gets to run before viewModelScope's Unconfined-dispatched emit completes, losing
        // the event. Run the test body itself on an UnconfinedTestDispatcher instead.
        runTest(UnconfinedTestDispatcher()) {
            taskRepository.seed(task(TODAY).copy(id = TaskId("recurring-task"), date = null))
            ruleRepository.seed(
                RecurrenceRule(
                    id = RecurrenceRuleId("rule-1"),
                    userId = OWNER,
                    ownerType = ExecutableKind.TASK,
                    ownerId = "recurring-task",
                    pattern = RecurrencePattern.Monthly(TODAY.dayOfMonth),
                    time = null,
                    startsOn = MONDAY_OF_TODAY,
                    endsOn = null,
                    sync = SYNC,
                ),
            )
            val vm = viewModel()
            val recurringItem = vm.itemOn(TODAY)
            var receivedEvent: PlanEvent? = null
            val job = launch { receivedEvent = vm.events.first() }

            vm.onRescheduleClicked(recurringItem)
            vm.onRescheduleDateSelected(TODAY.plusDays(3), RescheduleScope.THIS_AND_FUTURE)

            assertEquals(PlanEvent.RescheduleFailed, receivedEvent)
            val rules = ruleRepository.observeForOwner(ExecutableKind.TASK, "recurring-task").first()
            assertEquals(1, rules.size)
            assertEquals(MONDAY_OF_TODAY, rules.single().startsOn)
            assertNull(rules.single().endsOn)
            job.cancel()
        }

    @Test
    fun `undoing a completed item on Plan marks it not done and tombstones the Session`() =
        runTest {
            val seeded = task(TODAY)
            taskRepository.seed(seeded)
            val target = CompletionTarget.OneOff(ExecutableKind.TASK, seeded.id.value, TODAY)
            val saved =
                completeOccurrenceUseCase.execute(CompleteOccurrenceCommand(OWNER, target, ExecutionStatus.DONE))
            check(saved is AppResult.Success)
            val vm = viewModel()
            check(vm.itemOn(TODAY).isCompleted)

            vm.onCycleMark(vm.itemOn(TODAY))

            assertEquals(TaskStatus.PARTIAL, vm.itemOn(TODAY).taskStatus)
            vm.onCycleMark(vm.itemOn(TODAY))
            assertFalse(vm.itemOn(TODAY).isCompleted)
            assertEquals(emptyList<Any>(), sessionRepository.observeAll(OWNER).first())
        }

    @Test
    fun `undoing a completed item that carries notes is refused and emits CompletionFailed`() =
        // Same dispatcher mismatch as the THIS_AND_FUTURE Monthly-rule test above.
        runTest(UnconfinedTestDispatcher()) {
            val seeded = task(TODAY)
            taskRepository.seed(seeded)
            val target = CompletionTarget.OneOff(ExecutableKind.TASK, seeded.id.value, TODAY)
            val saved =
                completeOccurrenceUseCase.execute(
                    CompleteOccurrenceCommand(OWNER, target, ExecutionStatus.DONE, notes = "felt great"),
                )
            check(saved is AppResult.Success)
            val vm = viewModel()
            var receivedEvent: PlanEvent? = null
            val job = launch { receivedEvent = vm.events.first() }

            vm.onCycleMark(vm.itemOn(TODAY))

            assertEquals(PlanEvent.CompletionFailed, receivedEvent)
            assertTrue(vm.itemOn(TODAY).isCompleted)
            job.cancel()
        }

    @Test
    fun `cycling a repeat only touches its own day and rejects a stale tap`() =
        runTest {
            taskRepository.seed(task(TODAY).copy(date = null))
            ruleRepository.seed(
                RecurrenceRule(
                    id = RecurrenceRuleId("daily"),
                    userId = OWNER,
                    ownerType = ExecutableKind.TASK,
                    ownerId = "task-1",
                    pattern = RecurrencePattern.Daily,
                    time = null,
                    startsOn = MONDAY_OF_TODAY,
                    endsOn = null,
                    sync = SYNC,
                ),
            )
            val vm = viewModel()
            val yesterday = TODAY.plusDays(-1)
            vm.onCycleMark(vm.itemOn(yesterday))
            val pending = vm.itemOn(TODAY)
            vm.onCycleMark(pending)
            assertEquals(TaskStatus.DONE, vm.itemOn(TODAY).taskStatus)
            assertTrue(cycleAgendaMarkUseCase.execute(OWNER, pending) is AppResult.Failure)
            vm.onCycleMark(vm.itemOn(TODAY))
            assertEquals(TaskStatus.PARTIAL, vm.itemOn(TODAY).taskStatus)
            vm.onCycleMark(vm.itemOn(TODAY))
            assertEquals(TaskStatus.NOT_DONE, vm.itemOn(TODAY).taskStatus)
            assertEquals(TaskStatus.DONE, vm.itemOn(yesterday).taskStatus)
            val remaining = sessionRepository.observeAll(OWNER).first()
            assertEquals(yesterday, remaining.single().date)
        }

    @Test
    fun `an undated mark corrected in Plan after scheduling retains its original identity`() =
        runTest {
            val undated = task(TODAY).copy(date = null)
            taskRepository.seed(undated)
            val inbox = GetTaskInboxUseCase(taskRepository, sessionRepository)
            val rows = inbox.execute(OWNER).first()
            check(rows is AppResult.Success)
            val yesterday = TODAY.plusDays(-1)
            val done = cycleAgendaMarkUseCase.execute(OWNER, rows.value.single(), yesterday)
            assertTrue(done is AppResult.Success)
            val result = inbox.execute(OWNER).first()
            check(result is AppResult.Success)
            assertEquals(TaskStatus.DONE, result.value.single().status)
            taskRepository.seed(undated.copy(date = TODAY))
            val vm = viewModel()
            vm.onCycleMark(vm.itemOn(TODAY))
            val partial = sessionRepository.observeAll(OWNER).first()
            assertEquals(yesterday, partial.single().date)
            assertEquals(ExecutionStatus.PARTIAL, partial.single().status)
            vm.onCycleMark(vm.itemOn(TODAY))
            assertTrue(sessionRepository.observeAll(OWNER).first().isEmpty())
        }

    private fun PlanViewModel.itemOn(date: LocalDate) =
        (state.value as PlanUiState.Content)
            .agenda.days
            .single { it.date == date }
            .items
            .single()

    private fun LocalDate.plusDays(days: Int): LocalDate = LocalDate.fromEpochDays(toEpochDays() + days)
}
