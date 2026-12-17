package com.stepwise.data.repository

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.stepwise.core.common.AppResult
import com.stepwise.core.common.DomainEvent
import com.stepwise.core.common.DomainEventBus
import com.stepwise.core.common.FakeClock
import com.stepwise.core.common.FakeIdGenerator
import com.stepwise.core.database.ActivityEntity
import com.stepwise.core.database.StepwiseDatabase
import com.stepwise.core.database.SyncColumns
import com.stepwise.core.model.CompositionPlacement
import com.stepwise.core.model.ExecutableKind
import com.stepwise.core.model.ExecutionStatus
import com.stepwise.core.model.UserId
import com.stepwise.domain.usecase.CompleteOccurrenceUseCase
import com.stepwise.domain.usecase.GetCompositionDayUseCase
import com.stepwise.domain.usecase.GetCompositionOutcomeUseCase
import com.stepwise.domain.usecase.GetRoutineDaysUseCase
import com.stepwise.domain.usecase.MarkRoutineChildCommand
import com.stepwise.domain.usecase.MarkRoutineChildUseCase
import com.stepwise.domain.usecase.MetricResolver
import com.stepwise.domain.usecase.ResolveOccurrencesUseCase
import com.stepwise.domain.usecase.RoutineDay
import com.stepwise.domain.usecase.RoutinePlannedTime
import com.stepwise.domain.usecase.SaveRoutineCommand
import com.stepwise.domain.usecase.SaveRoutineUseCase
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import kotlin.time.Instant

/**
 * R-AC6's named strategy (`ARCHITECTURE.md` §605) / ADR-023 rule 1: "the current and previous
 * days keep their scheduled children and order... A membership edit takes effect on the next
 * local calendar day." The existing `RoutineBulkCompletionTest`/`CompositionRepositoryTest` cover
 * the "shift remaining" edit and the first-ever revision's cutover date, but neither exercises a
 * *second* revision that removes a child and checks the already-elapsed day the child was
 * completed on - this file's own gap, closed here against the real `CompositionRepositoryImpl`
 * rather than `FakeCompositionRepository` (whose own KDoc discloses it applies every revision
 * immediately, bypassing the cutover this criterion is about).
 */
@RunWith(RobolectricTestRunner::class)
class RoutineHistoryRecomputeTest {
    private val savedAt = Instant.parse("2026-12-04T12:00:00Z")
    private val date = LocalDate(2026, 12, 5)
    private val clock = FakeClock(savedAt)
    private val owner = UserId("owner")
    private val database =
        Room
            .inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), StepwiseDatabase::class.java)
            .allowMainThreadQueries()
            .build()
    private val sessions = SessionRepositoryImpl(database, clock)
    private val compositions = CompositionRepositoryImpl(database, clock)
    private val rules = RecurrenceRuleRepositoryImpl(database.recurrenceRuleDao())
    private val occurrences = RecurrenceOccurrenceRepositoryImpl(database)
    private val tasks = TaskRepositoryImpl(database.taskDao())
    private val events = RecordingEventBus()
    private val ids = FakeIdGenerator()
    private val activities = ActivityRepositoryImpl(database.activityDao())
    private val habits = HabitRepositoryImpl(database.habitDao())
    private val completion =
        CompleteOccurrenceUseCase(
            metricResolver = MetricResolver(tasks, activities, habits),
            recurrenceRuleRepository = rules,
            recurrenceOccurrenceRepository = occurrences,
            sessionRepository = sessions,
            taskRepository = tasks,
            idGenerator = ids,
            clock = clock,
            domainEventBus = events,
        )
    private val compositionDay = GetCompositionDayUseCase(compositions, ResolveOccurrencesUseCase(rules, occurrences))
    private val outcome = GetCompositionOutcomeUseCase(compositionDay, sessions, clock)
    private val agenda = GetRoutineDaysUseCase(compositions, compositionDay, outcome, clock)
    private val editor = SaveRoutineUseCase(compositions, ids, events)
    private val transaction = RoomCompositionBatchTransaction(database)
    private val receipts = RoomCompositionUndoRepository(database.compositionUndoDao())
    private val plannedTime = RoutinePlannedTime(MetricRepositoryImpl(database.metricDao()))
    private val mark =
        MarkRoutineChildUseCase(compositionDay, completion, sessions, receipts, transaction, events, plannedTime)

    @After
    fun closeDatabase() = database.close()

    @Test
    fun `removing a child in a new revision leaves the elapsed day's children and facts intact`() =
        runTest {
            database.activityDao().upsert(activity("walking"))
            database.activityDao().upsert(activity("reading"))
            val walking = dated("walking")
            val reading = dated("reading")
            val original = SaveRoutineCommand(owner, null, "Morning", listOf(walking, reading), TimeZone.UTC)
            val saved = editor.execute(original)
            check(saved is AppResult.Success)
            val routineId = saved.value.id

            val dueToday = routineOn(routineId, date)
            val walkingChild = dueToday.children.single { it.child.placement.sourceId == "walking" }
            val walkingTarget = walkingChild.child.target
            val markCommand =
                MarkRoutineChildCommand(owner, routineId, date, walkingTarget, ExecutionStatus.DONE)
            check(mark.execute(markCommand) is AppResult.Success)

            clock.advanceTo(Instant.parse("2026-12-05T23:00:00Z"))
            val cutover = LocalDate(2026, 12, 6)
            // A dated (no-pattern) placement is due only on its own exact startsOn
            // (GetCompositionDayUseCase.resolveLocalPlacement) - the removed "reading" aside, the
            // kept "walking" needs a startsOn moved onto-or-after the cutover to actually recur
            // there; reusing the original, already-elapsed startsOn would make it due nowhere at
            // all under the new revision, which would prove nothing about removal versus absence.
            val walkingGoingForward = walking.copy(startsOn = cutover)
            val revised = SaveRoutineCommand(owner, routineId, "Morning", listOf(walkingGoingForward), TimeZone.UTC)
            val resaved = editor.execute(revised)
            check(resaved is AppResult.Success)
            assertEquals(cutover, resaved.value.revision.effectiveOn)

            val historicalDay = routineOn(routineId, date)
            val historicalIds = historicalDay.children.map { it.child.placement.sourceId }.toSet()
            assertEquals(setOf("walking", "reading"), historicalIds)
            val historicalWalking = historicalDay.children.single { it.child.placement.sourceId == "walking" }
            assertEquals(ExecutionStatus.DONE, historicalWalking.status)
            val historicalReading = historicalDay.children.single { it.child.placement.sourceId == "reading" }
            assertEquals(null, historicalReading.status)

            val futureDay = routineOn(routineId, cutover)
            assertEquals(listOf("walking"), futureDay.children.map { it.child.placement.sourceId })
        }

    private suspend fun routineOn(
        routineId: String,
        date: LocalDate,
    ): RoutineDay {
        val result = agenda.execute(owner, date, TimeZone.UTC)
        check(result is AppResult.Success)
        return result.value.single { it.day.compositionId == routineId }
    }

    private fun activity(id: String) =
        ActivityEntity(id, owner.value, null, id, null, false, SyncColumns(savedAt, 1, null))

    private fun dated(id: String): CompositionPlacement =
        CompositionPlacement("placement-$id", ExecutableKind.ACTIVITY, id, null, null, date, null, null)

    private class RecordingEventBus : DomainEventBus {
        override val events = MutableSharedFlow<DomainEvent>()

        override suspend fun publish(event: DomainEvent) = Unit
    }
}
