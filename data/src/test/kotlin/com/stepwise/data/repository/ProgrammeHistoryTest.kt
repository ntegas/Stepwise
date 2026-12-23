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
import com.stepwise.domain.usecase.CompositionAdherence
import com.stepwise.domain.usecase.CompositionDay
import com.stepwise.domain.usecase.GetCompositionDayUseCase
import com.stepwise.domain.usecase.GetCompositionOutcomeUseCase
import com.stepwise.domain.usecase.GetCompositionPeriodHistoryUseCase
import com.stepwise.domain.usecase.MarkProgrammeChildCommand
import com.stepwise.domain.usecase.MarkProgrammeChildUseCase
import com.stepwise.domain.usecase.MetricResolver
import com.stepwise.domain.usecase.ResolveOccurrencesUseCase
import com.stepwise.domain.usecase.SaveProgrammeCommand
import com.stepwise.domain.usecase.SaveProgrammeUseCase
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
 * P6's named strategy (`ARCHITECTURE.md` §621): "period drill-down and edit/delete" for a
 * Programme's own dated (staged, not pattern-based) content, drilled through
 * [GetCompositionPeriodHistoryUseCase] rather than a single day. `RoutineHistoryRecomputeTest`
 * already proves the shared cutover mechanism for a *pattern*-scheduled Routine; this file proves
 * the same mechanism for a *dated* Programme placement (`startsOn`-pinned, no `pattern`), which is
 * Programme's own defining shape and untested elsewhere - staging a child one week later in a new
 * revision must leave the already-elapsed week's recorded outcome and adherence count intact.
 */
@RunWith(RobolectricTestRunner::class)
class ProgrammeHistoryTest {
    private val savedAt = Instant.parse("2026-12-04T12:00:00Z")
    private val weekOneDay = LocalDate(2026, 12, 5)
    private val weekTwoDay = LocalDate(2026, 12, 12)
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
    private val history = GetCompositionPeriodHistoryUseCase(compositionDay, outcome, clock)
    private val editor = SaveProgrammeUseCase(compositions, ids, events)
    private val transaction = RoomCompositionBatchTransaction(database)
    private val receipts = RoomCompositionUndoRepository(database.compositionUndoDao())
    private val mark = MarkProgrammeChildUseCase(compositionDay, completion, sessions, receipts, transaction, events)

    @After
    fun closeDatabase() = database.close()

    @Test
    fun `staging a new dated child in a later revision leaves the elapsed week's history and adherence intact`() =
        runTest {
            database.activityDao().upsert(activity("stretching"))
            database.activityDao().upsert(activity("strength"))
            val weekOne = dated("stretching", weekOneDay)
            val original = SaveProgrammeCommand(owner, null, "Plan", listOf(weekOne), TimeZone.UTC)
            val saved = editor.execute(original)
            check(saved is AppResult.Success)
            val programmeId = saved.value.id

            val dueWeekOne = programmeDay(programmeId, weekOneDay)
            val target = dueWeekOne.scheduledChildren.single().target
            val markCommand = MarkProgrammeChildCommand(owner, programmeId, weekOneDay, target, ExecutionStatus.DONE)
            check(mark.execute(markCommand) is AppResult.Success)

            clock.advanceTo(Instant.parse("2026-12-05T23:00:00Z"))
            val weekTwo = dated("strength", weekTwoDay)
            val revised = SaveProgrammeCommand(owner, programmeId, "Plan", listOf(weekOne, weekTwo), TimeZone.UTC)
            check(editor.execute(revised) is AppResult.Success)

            val range = weekOneDay..weekTwoDay
            val result = history.execute(owner, programmeId, range, TimeZone.UTC)
            check(result is AppResult.Success)

            val weekOneHistory = result.value.days.single { it.date == weekOneDay }
            assertEquals(listOf("stretching"), weekOneHistory.children.map { it.child.placement.sourceId })
            assertEquals(ExecutionStatus.DONE, weekOneHistory.children.single().status)

            // A dated (no-pattern) placement is due only on its own exact startsOn date
            // (GetCompositionDayUseCase.resolveLocalPlacement) - staging "strength" for weekTwoDay
            // doesn't make the already-past "stretching" (startsOn = weekOneDay) recur here too.
            val weekTwoHistory = result.value.days.single { it.date == weekTwoDay }
            val weekTwoIds = weekTwoHistory.children.map { it.child.placement.sourceId }.toSet()
            assertEquals(setOf("strength"), weekTwoIds)
            // Done (week one's stretching) + pending (week two's strength), counted exactly once
            // each across the whole range - no parent/child double-count.
            assertEquals(CompositionAdherence(done = 1, partial = 0, missed = 0, pending = 1), result.value.adherence)
        }

    private suspend fun programmeDay(
        programmeId: String,
        date: LocalDate,
    ): CompositionDay {
        val result = compositionDay.execute(owner, programmeId, date)
        check(result is AppResult.Success)
        return checkNotNull(result.value)
    }

    private fun activity(id: String) =
        ActivityEntity(id, owner.value, null, id, null, false, SyncColumns(savedAt, 1, null))

    private fun dated(
        id: String,
        date: LocalDate,
    ): CompositionPlacement =
        CompositionPlacement("placement-$id", ExecutableKind.ACTIVITY, id, null, null, date, null, null)

    private class RecordingEventBus : DomainEventBus {
        override val events = MutableSharedFlow<DomainEvent>()

        override suspend fun publish(event: DomainEvent) = Unit
    }
}
