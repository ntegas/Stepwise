package com.stepwise.data.repository

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.stepwise.core.common.AppError
import com.stepwise.core.common.AppResult
import com.stepwise.core.common.DomainEvent
import com.stepwise.core.common.DomainEventBus
import com.stepwise.core.common.FakeClock
import com.stepwise.core.common.FakeIdGenerator
import com.stepwise.core.database.ActivityEntity
import com.stepwise.core.database.StepwiseDatabase
import com.stepwise.core.database.SyncColumns
import com.stepwise.core.model.Composition
import com.stepwise.core.model.CompositionKind
import com.stepwise.core.model.CompositionPlacement
import com.stepwise.core.model.CompositionRevision
import com.stepwise.core.model.ExecutableKind
import com.stepwise.core.model.UserId
import com.stepwise.domain.fake.FakeCompositionRepository
import com.stepwise.domain.repository.CompositionBatchTransaction
import com.stepwise.domain.usecase.CompositionDay
import com.stepwise.domain.usecase.GetCompositionDayUseCase
import com.stepwise.domain.usecase.ResolveOccurrencesUseCase
import com.stepwise.domain.usecase.SaveProgrammeCommand
import com.stepwise.domain.usecase.SaveProgrammeUseCase
import com.stepwise.domain.usecase.ShiftRoutineScheduleUseCase
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import kotlin.time.Instant

/**
 * P7's named strategy (`ARCHITECTURE.md` §622): "move one vs shift remaining, identity/conflicts"
 * for Programme. ADR-024 decision 1: a dated Programme placement's "move" *is* an ordinary
 * revision edit to its `startsOn`, effective the next calendar day (no new occurrence-identity
 * concept) - proven here against the real cutover-aware `CompositionRepositoryImpl`, not the Fake
 * (whose own KDoc discloses it applies every revision immediately). ADR-024 decision 2
 * ("shift remaining") is `ShiftRoutineScheduleUseCase`-only: it explicitly rejects any composition
 * whose `kind != ROUTINE`, so Programme genuinely has no "shift remaining" mechanism today - that
 * boundary is asserted directly rather than left undocumented, so a future accidental loosening of
 * the kind check is caught here.
 */
@RunWith(RobolectricTestRunner::class)
class ProgrammeRescheduleTest {
    private val savedAt = Instant.parse("2026-12-04T12:00:00Z")
    private val originalDate = LocalDate(2026, 12, 5)
    private val movedDate = LocalDate(2026, 12, 12)
    private val clock = FakeClock(savedAt)
    private val owner = UserId("owner")
    private val database =
        Room
            .inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), StepwiseDatabase::class.java)
            .allowMainThreadQueries()
            .build()
    private val compositions = CompositionRepositoryImpl(database, clock)
    private val rules = RecurrenceRuleRepositoryImpl(database.recurrenceRuleDao())
    private val occurrences = RecurrenceOccurrenceRepositoryImpl(database)
    private val events = RecordingEventBus()
    private val ids = FakeIdGenerator()
    private val compositionDay = GetCompositionDayUseCase(compositions, ResolveOccurrencesUseCase(rules, occurrences))
    private val editor = SaveProgrammeUseCase(compositions, ids, events)

    @After
    fun closeDatabase() = database.close()

    @Test
    fun `moving a dated placement's date takes effect at the next-day cutover, not immediately`() =
        runTest {
            database.activityDao().upsert(activity("strength"))
            val original = dated("strength", originalDate)
            val saved = editor.execute(SaveProgrammeCommand(owner, null, "Plan", listOf(original), TimeZone.UTC))
            check(saved is AppResult.Success)
            val programmeId = saved.value.id

            clock.advanceTo(Instant.parse("2026-12-05T23:00:00Z"))
            val moved = dated("strength", movedDate)
            val revised = SaveProgrammeCommand(owner, programmeId, "Plan", listOf(moved), TimeZone.UTC)
            val resaved = editor.execute(revised)
            check(resaved is AppResult.Success)
            val cutover = LocalDate(2026, 12, 6)
            assertEquals(cutover, resaved.value.revision.effectiveOn)

            // The elapsed day still resolves through the pre-move revision - the original
            // placement's date, unaffected by the later edit.
            val historicalDay = dayOn(programmeId, originalDate)
            assertEquals(listOf("strength"), historicalDay.scheduledChildren.map { it.placement.sourceId })

            // Before the cutover, the moved date isn't due yet under the live revision.
            val notYetDue = dayOn(programmeId, cutover)
            assertEquals(emptyList<String>(), notYetDue.scheduledChildren.map { it.placement.sourceId })

            // On and after the moved date, the live (post-cutover) revision has it due.
            val dueOnMovedDate = dayOn(programmeId, movedDate)
            assertEquals(listOf("strength"), dueOnMovedDate.scheduledChildren.map { it.placement.sourceId })
        }

    @Test
    fun `shift remaining is Routine-only - a Programme id is rejected, not silently shifted`() =
        runTest {
            val placement = dated("strength", originalDate)
            val programme = Composition("programme", CompositionKind.PROGRAMME, listOf(revision(placement)))
            val fakeCompositions = FakeCompositionRepository(mapOf(owner to listOf(programme)))
            val shift =
                ShiftRoutineScheduleUseCase(fakeCompositions, NoOpBatchTransaction, clock, RecordingEventBus())

            val result = shift.execute(owner, "programme", TimeZone.UTC)

            check(result is AppResult.Failure)
            assertTrue(result.error is AppError.Validation)
        }

    private suspend fun dayOn(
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

    private fun revision(vararg placements: CompositionPlacement) =
        CompositionRevision(originalDate, "Plan", placements.toList())

    private object NoOpBatchTransaction : CompositionBatchTransaction {
        override suspend fun <T> run(block: suspend () -> AppResult<T>): AppResult<T> = block()
    }

    private class RecordingEventBus : DomainEventBus {
        override val events = MutableSharedFlow<DomainEvent>()

        override suspend fun publish(event: DomainEvent) = Unit
    }
}
