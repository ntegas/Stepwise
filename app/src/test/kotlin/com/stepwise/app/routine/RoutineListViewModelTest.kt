package com.stepwise.app.routine

import com.stepwise.core.common.FakeClock
import com.stepwise.core.common.plusDays
import com.stepwise.core.model.Composition
import com.stepwise.core.model.CompositionKind
import com.stepwise.core.model.CompositionPlacement
import com.stepwise.core.model.CompositionRevision
import com.stepwise.core.model.ExecutableKind
import com.stepwise.core.model.RecurrencePattern
import com.stepwise.core.model.UserId
import com.stepwise.domain.fake.FakeAuthRepository
import com.stepwise.domain.fake.FakeCompositionRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.datetime.TimeZone
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import kotlin.time.Instant

private val NOW = Instant.fromEpochMilliseconds(1_700_000_000_000)
private val USER = UserId("user-1")

/**
 * NAVIGATION_FIX_PROMPTS.md Block 4, mirroring [com.stepwise.app.programme.ProgrammeListViewModel]'s
 * own (untested) pattern - this is the first test coverage either sibling has, written for the
 * new one since [FakeCompositionRepository] and the [nextScheduledDateOnOrAfter] resolution it
 * depends on were both already exercised by [RoutineEditorViewModelTest] and
 * [RoutineNextOccurrenceTest] respectively.
 */
class RoutineListViewModelTest {
    private val clock = FakeClock(NOW)
    private val today = clock.todayIn(TimeZone.currentSystemDefault())

    @BeforeEach
    fun setMainDispatcher() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @AfterEach
    fun resetMainDispatcher() = Dispatchers.resetMain()

    private fun viewModel(compositions: FakeCompositionRepository) =
        RoutineListViewModel(FakeAuthRepository(USER), compositions, clock)

    @Test
    fun `lists Routines by their current title, sorted, excluding Programmes`() =
        runTest {
            val routineB = routine("routine-b", "Evening wind-down")
            val routineA = routine("routine-a", "Morning routine")
            val programme = programme("programme-1", "Half marathon")
            val compositions = FakeCompositionRepository(mapOf(USER to listOf(routineB, routineA, programme)))

            val state = viewModel(compositions).state.value

            assertEquals(listOf("Evening wind-down", "Morning routine"), state.routines.map { it.title })
        }

    @Test
    fun `a routine's openDate is the next date its placement is actually scheduled`() =
        runTest {
            val futureStart = today.plusDays(3)
            val placement =
                CompositionPlacement(
                    id = "step-1",
                    sourceType = ExecutableKind.ACTIVITY,
                    sourceId = "activity-1",
                    ruleId = null,
                    pattern = RecurrencePattern.Daily,
                    startsOn = futureStart,
                    endsOn = null,
                    time = null,
                )
            val routine =
                Composition(
                    "routine-1",
                    CompositionKind.ROUTINE,
                    listOf(CompositionRevision(today, "Morning routine", listOf(placement))),
                )
            val compositions = FakeCompositionRepository(mapOf(USER to listOf(routine)))

            val state = viewModel(compositions).state.value

            assertEquals(futureStart, state.routines.single().openDate)
        }

    @Test
    fun `a routine edited today shows tomorrow's revision, not today's stale one`() =
        runTest {
            val staleStep =
                CompositionPlacement(
                    id = "step-old",
                    sourceType = ExecutableKind.ACTIVITY,
                    sourceId = "activity-1",
                    ruleId = null,
                    pattern = RecurrencePattern.Daily,
                    startsOn = today,
                    endsOn = null,
                    time = null,
                )
            val newStep = staleStep.copy(id = "step-new", startsOn = today.plusDays(5))
            val routine =
                Composition(
                    "routine-1",
                    CompositionKind.ROUTINE,
                    listOf(
                        CompositionRevision(today, "Before the edit", listOf(staleStep)),
                        CompositionRevision(today.plusDays(1), "After the edit", listOf(newStep)),
                    ),
                )
            val compositions = FakeCompositionRepository(mapOf(USER to listOf(routine)))

            val state = viewModel(compositions).state.value

            val summary = state.routines.single()
            assertEquals("After the edit", summary.title)
            assertEquals(today.plusDays(5), summary.openDate)
        }

    @Test
    fun `a brand-new routine whose only revision has not taken effect yet still appears`() =
        runTest {
            val routine =
                Composition(
                    "routine-1",
                    CompositionKind.ROUTINE,
                    listOf(CompositionRevision(today.plusDays(1), "Brand new routine", emptyList())),
                )
            val compositions = FakeCompositionRepository(mapOf(USER to listOf(routine)))

            val state = viewModel(compositions).state.value

            assertEquals(listOf("Brand new routine"), state.routines.map { it.title })
        }

    @Test
    fun `an on-demand-only routine falls back to today and is flagged as not scheduled`() =
        runTest {
            val routine = routine("routine-1", "Stretching")
            val compositions = FakeCompositionRepository(mapOf(USER to listOf(routine)))

            val state = viewModel(compositions).state.value

            val summary = state.routines.single()
            assertEquals(today, summary.openDate)
            assertEquals(false, summary.hasUpcomingOccurrence)
        }

    @Test
    fun `signed out shows the signed-out state instead of an empty list`() =
        runTest {
            val mutable = RoutineListViewModel(FakeAuthRepository(null), FakeCompositionRepository(), clock)

            val state = mutable.state.value

            assertTrue(state.signedOut)
            assertEquals(false, state.loading)
        }

    private fun routine(
        id: String,
        title: String,
    ): Composition = Composition(id, CompositionKind.ROUTINE, listOf(CompositionRevision(today, title, emptyList())))

    private fun programme(
        id: String,
        title: String,
    ): Composition = Composition(id, CompositionKind.PROGRAMME, listOf(CompositionRevision(today, title, emptyList())))
}
