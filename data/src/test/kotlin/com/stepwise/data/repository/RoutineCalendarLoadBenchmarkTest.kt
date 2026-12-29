package com.stepwise.data.repository

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.stepwise.core.common.AppResult
import com.stepwise.core.common.DomainEvent
import com.stepwise.core.common.DomainEventBus
import com.stepwise.core.common.FakeClock
import com.stepwise.core.common.FakeIdGenerator
import com.stepwise.core.common.plusDays
import com.stepwise.core.database.ActivityEntity
import com.stepwise.core.database.StepwiseDatabase
import com.stepwise.core.database.SyncColumns
import com.stepwise.core.model.CompositionPlacement
import com.stepwise.core.model.ExecutableKind
import com.stepwise.core.model.RecurrencePattern
import com.stepwise.core.model.UserId
import com.stepwise.domain.usecase.GetCompositionDayUseCase
import com.stepwise.domain.usecase.GetCompositionOutcomeUseCase
import com.stepwise.domain.usecase.GetRoutineDaysUseCase
import com.stepwise.domain.usecase.ResolveOccurrencesUseCase
import com.stepwise.domain.usecase.SaveRoutineCommand
import com.stepwise.domain.usecase.SaveRoutineUseCase
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import kotlin.time.Instant
import kotlin.time.measureTime

/**
 * FB-calendar step 1: measure before optimizing (owner instruction). [GetRoutineDaysUseCase]
 * has no batch/range variant and [RoutineAgendaViewModel][com.stepwise.app.routine.
 * RoutineAgendaViewModel]'s `refresh()` calls it once per date, sequentially, inside a
 * `for (date in dates)` loop - for a month view that's ~31 sequential calls, each walking every
 * routine and issuing several suspend DB round trips per routine (composition lookup, placement
 * resolution, per-child session read). This measures that real cost on an actual Room database
 * (not a fake, where every call is near-zero) and compares it against a bounded-concurrency
 * variant, so the decision to add parallelism to `refresh()` is based on a number, not a guess.
 */
@RunWith(RobolectricTestRunner::class)
class RoutineCalendarLoadBenchmarkTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val databaseName = "routine-calendar-benchmark.db"
    private val owner = UserId("owner")
    private val zone = TimeZone.UTC

    // Routines must be active well before the measured month so saveNextRevision's "effective
    // tomorrow" rule (CompositionRepositoryImpl.saveNextRevision) never clips the range below.
    private val seededAt = Instant.parse("2026-11-01T08:00:00Z")
    private val seedDate = LocalDate(2026, 11, 1)
    private val monthStart = LocalDate(2026, 12, 1)
    private val monthDates = (0 until 31).map { monthStart.plusDays(it) }

    private val database =
        Room.databaseBuilder(context, StepwiseDatabase::class.java, databaseName).allowMainThreadQueries().build()
    private val clock = FakeClock(seededAt)
    private val compositions = CompositionRepositoryImpl(database, clock)
    private val rules = RecurrenceRuleRepositoryImpl(database.recurrenceRuleDao())
    private val occurrences = RecurrenceOccurrenceRepositoryImpl(database)
    private val sessions = SessionRepositoryImpl(database, clock)
    private val ids = FakeIdGenerator()
    private val events: DomainEventBus =
        object : DomainEventBus {
            override val events = MutableSharedFlow<DomainEvent>()

            override suspend fun publish(event: DomainEvent) = Unit
        }
    private val compositionDay = GetCompositionDayUseCase(compositions, ResolveOccurrencesUseCase(rules, occurrences))
    private val outcome = GetCompositionOutcomeUseCase(compositionDay, sessions, clock)
    private val agenda = GetRoutineDaysUseCase(compositions, compositionDay, outcome, clock)
    private val editor = SaveRoutineUseCase(compositions, ids, events)

    @After
    fun removeTestDatabase() {
        database.close()
        context.deleteDatabase(databaseName)
    }

    private suspend fun seedRoutines(
        count: Int,
        stepsPerRoutine: Int,
    ) {
        val sync = SyncColumns(seededAt, 1, null)
        for (r in 0 until count) {
            for (s in 0 until stepsPerRoutine) {
                val sourceId = "r$r-a$s"
                database.activityDao().upsert(ActivityEntity(sourceId, owner.value, null, sourceId, null, false, sync))
            }
            val placements =
                (0 until stepsPerRoutine).map { s ->
                    val sourceId = "r$r-a$s"
                    CompositionPlacement(
                        id = "placement-$sourceId",
                        sourceType = ExecutableKind.ACTIVITY,
                        sourceId = sourceId,
                        ruleId = null,
                        pattern = RecurrencePattern.Daily,
                        startsOn = seedDate,
                        endsOn = null,
                        time = null,
                    )
                }
            val saved = editor.execute(SaveRoutineCommand(owner, null, "Routine $r", placements, zone))
            check(saved is AppResult.Success) { "seed failed for routine $r: $saved" }
        }
    }

    @Test
    fun `month load - sequential vs bounded-parallel, 5 routines x 3 steps`() =
        runTest {
            seedRoutines(count = 5, stepsPerRoutine = 3)

            // Warm-up (JIT/Robolectric shadow init cost) - discarded.
            runSequential()

            val sequential = measureTime { runSequential() }
            val parallel = measureTime { runParallel(maxConcurrent = 4) }

            println(
                "RoutineCalendarLoadBenchmark: 31 dates x 5 routines x 3 steps -> " +
                    "sequential=${sequential.inWholeMilliseconds}ms, " +
                    "bounded-parallel(4)=${parallel.inWholeMilliseconds}ms",
            )
        }

    private suspend fun runSequential() {
        for (date in monthDates) {
            val result = agenda.execute(owner, date, zone)
            check(result is AppResult.Success)
            assertEquals(5, result.value.size)
        }
    }

    private suspend fun runParallel(maxConcurrent: Int) =
        coroutineScope {
            val semaphore = Semaphore(maxConcurrent)
            val deferred =
                monthDates.map { date ->
                    async {
                        semaphore.withPermit {
                            val result = agenda.execute(owner, date, zone)
                            check(result is AppResult.Success)
                            result.value.size
                        }
                    }
                }
            deferred.forEach { assertEquals(5, it.await()) }
        }
}
