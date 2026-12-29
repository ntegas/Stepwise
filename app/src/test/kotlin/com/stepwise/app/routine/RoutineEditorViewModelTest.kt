package com.stepwise.app.routine

import androidx.lifecycle.SavedStateHandle
import com.stepwise.app.navigation.ROUTINE_STEP_SEPARATOR
import com.stepwise.core.common.AppResult
import com.stepwise.core.common.DomainEventBusImpl
import com.stepwise.core.common.FakeClock
import com.stepwise.core.common.FakeIdGenerator
import com.stepwise.core.common.plusDays
import com.stepwise.core.model.Activity
import com.stepwise.core.model.ActivityId
import com.stepwise.core.model.Composition
import com.stepwise.core.model.CompositionKind
import com.stepwise.core.model.CompositionPlacement
import com.stepwise.core.model.CompositionRevision
import com.stepwise.core.model.ExecutableKind
import com.stepwise.core.model.GoalId
import com.stepwise.core.model.RecurrencePattern
import com.stepwise.core.model.SyncMetadata
import com.stepwise.core.model.UserId
import com.stepwise.domain.fake.DirectCompositionBatchTransaction
import com.stepwise.domain.fake.FakeActivityRepository
import com.stepwise.domain.fake.FakeAuthRepository
import com.stepwise.domain.fake.FakeCompositionRepository
import com.stepwise.domain.fake.FakeLifeAreaRepository
import com.stepwise.domain.usecase.CreateActivityUseCase
import com.stepwise.domain.usecase.SaveRoutineUseCase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import kotlin.time.Instant

private val NOW = Instant.fromEpochMilliseconds(1_700_000_000_000)
private val USER = UserId("user-1")

/**
 * Regression test for a confirmed on-device bug (reported by the product owner, see
 * PROJECT_STATE.md): a brand-new routine's children were always scheduled to start tomorrow,
 * so a routine created today never appeared on Today at all until the next day. The
 * cutover-to-tomorrow rule exists to protect an *existing* routine's already-resolved history
 * on an edit (same precedent as `SaveTaskWeekdaysUseCase`) - a brand-new routine has no history
 * to protect, so it must start today.
 */
class RoutineEditorViewModelTest {
    private val clock = FakeClock(NOW)
    private val activityRepository = FakeActivityRepository()
    private val authRepository = FakeAuthRepository(USER)
    private val today = clock.todayIn(TimeZone.currentSystemDefault())

    @BeforeEach
    fun setMainDispatcher() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @AfterEach
    fun resetMainDispatcher() = Dispatchers.resetMain()

    @Test
    fun `creating a new routine starts its children today, not tomorrow`() =
        runTest {
            val step1 = activity("step-1")
            val step2 = activity("step-2")
            activityRepository.seed(step1)
            activityRepository.seed(step2)
            val compositions = FakeCompositionRepository()
            val viewModel = viewModel(compositions, SavedStateHandle())

            viewModel.title("Morning Routine")
            viewModel.toggle(step1.id)
            viewModel.toggle(step2.id)
            check(viewModel.state.value.canSave)
            viewModel.save()

            val saved = compositions.getAll(USER)
            check(saved is AppResult.Success)
            val composition = saved.value.single()
            val revision = composition.revisions.single()
            assertEquals(2, revision.placements.size)
            revision.placements.forEach { assertEquals(today, it.startsOn) }
        }

    @Test
    fun `saving a new routine whose only step skips today sets the next due date`() =
        runTest {
            val step = activity("step-1")
            activityRepository.seed(step)
            val compositions = FakeCompositionRepository()
            val viewModel = viewModel(compositions, SavedStateHandle())
            val nextDue = today.plusDays(2)

            viewModel.title("Gym split")
            viewModel.toggle(step.id)
            viewModel.schedule(step.id, RecurrencePattern.Weekly(setOf(nextDue.dayOfWeek)))
            check(viewModel.state.value.canSave)
            viewModel.save()

            assertEquals(nextDue, viewModel.state.value.savedNextDueDate)
            assertEquals(true, viewModel.state.value.savedCanOpenCalendar)
        }

    @Test
    fun `saving a new routine whose step is scheduled today sets no confirmation`() =
        runTest {
            val step = activity("step-1")
            activityRepository.seed(step)
            val compositions = FakeCompositionRepository()
            val viewModel = viewModel(compositions, SavedStateHandle())

            viewModel.title("Daily step")
            viewModel.toggle(step.id)
            viewModel.schedule(step.id, RecurrencePattern.Weekly(setOf(today.dayOfWeek)))
            check(viewModel.state.value.canSave)
            viewModel.save()

            assertEquals(null, viewModel.state.value.savedNextDueDate)
        }

    @Test
    fun `editing an existing routine's schedule still defers to tomorrow`() =
        runTest {
            val step = activity("step-1")
            activityRepository.seed(step)
            val placement =
                CompositionPlacement(
                    id = step.id.value,
                    sourceType = ExecutableKind.ACTIVITY,
                    sourceId = step.id.value,
                    ruleId = null,
                    pattern = RecurrencePattern.Daily,
                    startsOn = today,
                    endsOn = null,
                    time = null,
                )
            val existing =
                Composition(
                    "routine-1",
                    CompositionKind.ROUTINE,
                    listOf(CompositionRevision(today, "Morning Routine", listOf(placement))),
                )
            val compositions = FakeCompositionRepository(mapOf(USER to listOf(existing)))
            val viewModel = viewModel(compositions, SavedStateHandle(mapOf("routineId" to "routine-1")))

            viewModel.schedule(step.id, RecurrencePattern.EveryNDays(2))
            check(viewModel.state.value.canSave)
            viewModel.save()

            val saved = compositions.getAll(USER)
            check(saved is AppResult.Success)
            val composition = saved.value.single()
            val revision = composition.revisions.last()
            assertEquals(today.plusDays(1), revision.placements.single().startsOn)
            assertEquals(null, viewModel.state.value.savedNextDueDate)
        }

    @Test
    fun `cycle-day scheduling phases each step by its day in the cycle`() =
        runTest {
            val step1 = activity("step-1")
            val step2 = activity("step-2")
            activityRepository.seed(step1)
            activityRepository.seed(step2)
            val compositions = FakeCompositionRepository()
            val viewModel = viewModel(compositions, SavedStateHandle())

            viewModel.title("Split")
            viewModel.toggle(step1.id)
            viewModel.toggle(step2.id)
            viewModel.enableCycleDay(step1.id)
            viewModel.enableCycleDay(step2.id)
            viewModel.setCycleLength(2)
            viewModel.setCycleDay(step2.id, 1)
            check(viewModel.state.value.canSave)
            viewModel.save()

            val saved = compositions.getAll(USER)
            check(saved is AppResult.Success)
            val placements =
                saved.value
                    .single()
                    .revisions
                    .single()
                    .placements
                    .associateBy { it.sourceId }
            assertEquals(today, placements.getValue(step1.id.value).startsOn)
            assertEquals(today.plusDays(1), placements.getValue(step2.id.value).startsOn)
            assertEquals(RecurrencePattern.EveryNDays(2), placements.getValue(step1.id.value).pattern)
            assertEquals(RecurrencePattern.EveryNDays(2), placements.getValue(step2.id.value).pattern)
        }

    @Test
    fun `editing a cycle-day routine without touching schedule keeps each step's own day`() =
        runTest {
            val step1 = activity("step-1")
            val step2 = activity("step-2")
            activityRepository.seed(step1)
            activityRepository.seed(step2)
            val placement1 =
                CompositionPlacement(
                    id = step1.id.value,
                    sourceType = ExecutableKind.ACTIVITY,
                    sourceId = step1.id.value,
                    ruleId = null,
                    pattern = RecurrencePattern.EveryNDays(2),
                    startsOn = today,
                    endsOn = null,
                    time = null,
                )
            val placement2 =
                placement1.copy(id = step2.id.value, sourceId = step2.id.value, startsOn = today.plusDays(1))
            val existing =
                Composition(
                    "routine-1",
                    CompositionKind.ROUTINE,
                    listOf(CompositionRevision(today, "Split", listOf(placement1, placement2))),
                )
            val compositions = FakeCompositionRepository(mapOf(USER to listOf(existing)))
            val viewModel = viewModel(compositions, SavedStateHandle(mapOf("routineId" to "routine-1")))

            check(viewModel.state.value.cycleDayOffsets[step1.id] == 0)
            check(viewModel.state.value.cycleDayOffsets[step2.id] == 1)
            check(viewModel.state.value.canSave)
            viewModel.title("Renamed split")
            viewModel.save()

            val saved = compositions.getAll(USER)
            check(saved is AppResult.Success)
            val revision =
                saved.value
                    .single()
                    .revisions
                    .last()
            assertEquals("Renamed split", revision.title)
            assertEquals(listOf(placement1, placement2), revision.placements)
        }

    @Test
    fun `copying a cycle day duplicates its steps onto another day`() =
        runTest {
            val step1 = activity("step-1")
            activityRepository.seed(step1)
            val compositions = FakeCompositionRepository()
            val viewModel = viewModel(compositions, SavedStateHandle())

            viewModel.title("Split")
            viewModel.toggle(step1.id)
            viewModel.enableCycleDay(step1.id)
            viewModel.setCycleLength(3)
            viewModel.copyCycleDay(sourceDay = 0, targetDay = 2)

            val state = viewModel.state.value
            val copiedId = state.ordered.last()
            assertEquals(0, state.cycleDayOffsets[step1.id])
            assertEquals(2, state.cycleDayOffsets[copiedId])
            assertEquals("step-1", state.newSteps[copiedId])
            assertEquals(RecurrencePattern.EveryNDays(3), state.schedules[copiedId])
        }

    @Test
    fun `new routine keeps the action date time and weekdays while one step chooses its own days`() =
        runTest {
            val compositions = FakeCompositionRepository()
            val start = today.plusDays(3)
            val args =
                mapOf(
                    "actionTitle" to "Workout",
                    "actionSteps" to "Warm-up",
                    "actionDate" to start.toString(),
                    "actionTime" to "19:15",
                    "actionWeekdays" to "MONDAY,WEDNESDAY",
                )
            val model = viewModel(compositions, SavedStateHandle(args))
            model.addDraftStep("Boxing")
            model.schedule(
                model.state.value.ordered
                    .last(),
                RecurrencePattern.Weekly(setOf(DayOfWeek.FRIDAY)),
            )
            model.save()

            val saved = compositions.getAll(USER)
            check(saved is AppResult.Success)
            val placements =
                saved.value
                    .single()
                    .revisions
                    .single()
                    .placements
            assertEquals(2, placements.size)
            placements.forEach {
                assertEquals(start, it.startsOn)
                assertEquals(LocalTime(19, 15), it.time)
            }
            val shared = RecurrencePattern.Weekly(setOf(DayOfWeek.MONDAY, DayOfWeek.WEDNESDAY))
            assertEquals(shared, placements.first().pattern)
            assertEquals(RecurrencePattern.Weekly(setOf(DayOfWeek.FRIDAY)), placements.last().pattern)
        }

    @Test
    fun `steps carried over from the Task form seed the draft without data loss`() =
        runTest {
            val compositions = FakeCompositionRepository()
            val carried = "Push-ups$ROUTINE_STEP_SEPARATOR Pull-ups "
            val handle = SavedStateHandle(mapOf("actionTitle" to "Workout", "actionSteps" to carried))
            val viewModel = viewModel(compositions, handle)

            val state = viewModel.state.value
            assertEquals("Workout", state.title)
            assertEquals(listOf("Push-ups", "Pull-ups"), state.ordered.map { state.newSteps.getValue(it) })
            check(viewModel.state.value.canSave)
        }

    @Test
    fun `a new routine created from a goal carries the goal as a display-only shortcut`() =
        runTest {
            val compositions = FakeCompositionRepository()
            val args =
                mapOf("actionTitle" to "Workout", "actionSteps" to "Warm-up", "goalId" to "goal-1")
            val viewModel = viewModel(compositions, SavedStateHandle(args))
            check(viewModel.state.value.canSave)
            viewModel.save()

            val saved = compositions.getAll(USER)
            check(saved is AppResult.Success)
            assertEquals(GoalId("goal-1"), saved.value.single().goalId)
        }

    @Test
    fun `editing an existing routine never re-sets its goal shortcut from nav args`() =
        runTest {
            val step = activity("step-1")
            activityRepository.seed(step)
            val placement =
                CompositionPlacement(
                    id = step.id.value,
                    sourceType = ExecutableKind.ACTIVITY,
                    sourceId = step.id.value,
                    ruleId = null,
                    pattern = RecurrencePattern.Daily,
                    startsOn = today,
                    endsOn = null,
                    time = null,
                )
            val existing =
                Composition(
                    "routine-1",
                    CompositionKind.ROUTINE,
                    listOf(CompositionRevision(today, "Morning Routine", listOf(placement))),
                )
            val compositions = FakeCompositionRepository(mapOf(USER to listOf(existing)))
            // routineEdit/{id} declares no goalId argument, so this key should never be present
            // in practice - still, the ViewModel itself must ignore it when mode isn't "new".
            val handle = SavedStateHandle(mapOf("routineId" to "routine-1", "goalId" to "goal-1"))
            val viewModel = viewModel(compositions, handle)

            viewModel.schedule(step.id, RecurrencePattern.EveryNDays(2))
            check(viewModel.state.value.canSave)
            viewModel.save()

            val saved = compositions.getAll(USER)
            check(saved is AppResult.Success)
            assertEquals(null, saved.value.single().goalId)
        }

    @Test
    fun `a past start cannot silently become a new daily routine today`() =
        runTest {
            val compositions = FakeCompositionRepository()
            val args = mapOf("actionTitle" to "Run", "actionSteps" to "Warm-up", "actionDate" to "2000-01-01")
            val model = viewModel(compositions, SavedStateHandle(args))
            check(model.state.value.scheduleUnavailable)
            check(!model.state.value.canSave)
            model.save()
            val saved = compositions.getAll(USER)
            check(saved is AppResult.Success && saved.value.isEmpty())
        }

    private fun viewModel(
        compositions: FakeCompositionRepository,
        handle: SavedStateHandle,
    ): RoutineEditorViewModel =
        RoutineEditorViewModel(
            auth = authRepository,
            activities = activityRepository,
            compositions = compositions,
            saveRoutine = SaveRoutineUseCase(compositions, FakeIdGenerator(), DomainEventBusImpl()),
            clock = clock,
            createActivity =
                CreateActivityUseCase(
                    activityRepository,
                    FakeLifeAreaRepository(),
                    FakeIdGenerator("activity"),
                    clock,
                ),
            transaction = DirectCompositionBatchTransaction,
            handle = handle,
        )
}

private fun activity(id: String): Activity =
    Activity(
        id = ActivityId(id),
        userId = USER,
        lifeAreaId = null,
        title = id,
        icon = null,
        archived = false,
        sync = SyncMetadata(NOW, 1, null),
    )
