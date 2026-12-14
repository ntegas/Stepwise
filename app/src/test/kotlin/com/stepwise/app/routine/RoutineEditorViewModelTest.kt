package com.stepwise.app.routine

import androidx.lifecycle.SavedStateHandle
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
