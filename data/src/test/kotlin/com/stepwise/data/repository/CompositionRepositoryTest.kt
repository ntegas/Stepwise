package com.stepwise.data.repository

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.stepwise.core.common.AppError
import com.stepwise.core.common.AppResult
import com.stepwise.core.common.FakeClock
import com.stepwise.core.database.ActivityEntity
import com.stepwise.core.database.RecurrenceRuleEntity
import com.stepwise.core.database.StepwiseDatabase
import com.stepwise.core.database.SyncColumns
import com.stepwise.core.model.Composition
import com.stepwise.core.model.CompositionKind
import com.stepwise.core.model.CompositionPlacement
import com.stepwise.core.model.CompositionRevisionAtDate
import com.stepwise.core.model.ExecutableKind
import com.stepwise.core.model.RecurrencePattern
import com.stepwise.core.model.RecurrenceRuleId
import com.stepwise.core.model.UserId
import com.stepwise.domain.repository.SaveCompositionRevisionCommand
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

@RunWith(RobolectricTestRunner::class)
class CompositionRepositoryTest {
    private val now = Instant.parse("2026-12-04T23:30:00Z")
    private val owner = UserId("owner")
    private val other = UserId("other")
    private val sync = SyncColumns(now, 1, null)
    private val database =
        Room
            .inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), StepwiseDatabase::class.java)
            .allowMainThreadQueries()
            .build()
    private val repository = CompositionRepositoryImpl(database, FakeClock(now))

    @After
    fun closeDatabase() {
        database.close()
    }

    @Test
    fun `owner history returns the revision on the next local date made by the clock`() =
        runTest {
            seedActivity("walking", owner)
            val placement = onDemand("walking")
            val command =
                SaveCompositionRevisionCommand(
                    owner,
                    "routine",
                    CompositionKind.ROUTINE,
                    "Morning",
                    listOf(placement),
                    TimeZone.of("Europe/Athens"),
                )
            val saved = repository.saveNextRevision(command)
            check(saved is AppResult.Success)
            assertEquals(LocalDate(2026, 12, 6), saved.value.effectiveOn)
            seedActivity("reading", other)
            val otherCommand =
                command.copy(
                    userId = other,
                    title = "Evening",
                    placements = listOf(onDemand("reading")),
                    timeZone = TimeZone.UTC,
                )
            val otherSaved = repository.saveNextRevision(otherCommand)
            check(otherSaved is AppResult.Success)
            val expected = Composition("routine", CompositionKind.ROUTINE, listOf(saved.value))
            val otherExpected = Composition("routine", CompositionKind.ROUTINE, listOf(otherSaved.value))
            assertEquals(AppResult.Success(listOf(expected)), repository.getAll(owner))
            assertEquals(AppResult.Success(listOf(otherExpected)), repository.getAll(other))
            val queriedDay = LocalDate(2026, 12, 5)
            assertEquals(AppResult.Success(null), repository.getRevisionAtDate(owner, "routine", queriedDay))
            val otherRevision = CompositionRevisionAtDate("routine", CompositionKind.ROUTINE, otherSaved.value)
            assertEquals(AppResult.Success(otherRevision), repository.getRevisionAtDate(other, "routine", queriedDay))
            val programme = command.copy(compositionId = "programme", kind = CompositionKind.PROGRAMME)
            check(repository.saveNextRevision(programme) is AppResult.Success)
            val privateRoutine = otherCommand.copy(compositionId = "private-routine")
            check(repository.saveNextRevision(privateRoutine) is AppResult.Success)
            assertEquals(AppResult.Success(listOf("routine")), repository.getRoutineIds(owner))
            assertEquals(AppResult.Success(listOf("private-routine", "routine")), repository.getRoutineIds(other))
            // FB-W07 security review (MEDIUM): getProgrammeIds had no cross-user assertion of
            // its own, even though "programme" above is owned by `owner` and `other` already has
            // compositions seeded here - the parallel case to the two Routine assertions above.
            assertEquals(AppResult.Success(listOf("programme")), repository.getProgrammeIds(owner))
            assertEquals(AppResult.Success(emptyList<String>()), repository.getProgrammeIds(other))
        }

    @Test
    fun `foreign children and rules for a different source leave no partial composition`() =
        runTest {
            seedActivity("foreign", other)
            seedActivity("walking", owner)
            seedActivity("running", owner)
            val start = LocalDate(2026, 12, 6)
            database.recurrenceRuleDao().upsert(
                RecurrenceRuleEntity(
                    "rule",
                    owner.value,
                    ExecutableKind.ACTIVITY,
                    "running",
                    RecurrencePattern.Daily,
                    null,
                    start,
                    null,
                    sync,
                ),
            )
            val mismatchedRule =
                onDemand("walking").copy(
                    ruleId = RecurrenceRuleId("rule"),
                    pattern = RecurrencePattern.Daily,
                    startsOn = start,
                )
            for (placement in listOf(onDemand("foreign"), mismatchedRule)) {
                val command =
                    SaveCompositionRevisionCommand(
                        owner,
                        "routine",
                        CompositionKind.ROUTINE,
                        "Morning",
                        listOf(placement),
                        TimeZone.UTC,
                    )
                val result = repository.saveNextRevision(command)
                check(result is AppResult.Failure)
                assertTrue(result.error is AppError.Auth)
            }
            assertEquals(AppResult.Success(emptyList<Composition>()), repository.getAll(owner))
        }

    @Test
    fun `a stale expected date together with a foreign-owned placement never partially writes`() =
        runTest {
            // FB-W08/W09 security review (MEDIUM, advisory): the optimistic-concurrency check
            // (`changedDate`) is tested on its own and the ownership check (`unavailable`) is
            // tested on its own, but never together - this pins down that whichever the `when`
            // picks first, the other failure mode still blocks the write; there is no path where
            // a stale-date command sneaks past because it also happens to be foreign-owned, or
            // vice versa.
            seedActivity("foreign", other)
            val staleDate = LocalDate(2026, 12, 6)
            val command =
                SaveCompositionRevisionCommand(
                    owner,
                    "routine",
                    CompositionKind.ROUTINE,
                    "Morning",
                    listOf(onDemand("foreign")),
                    TimeZone.UTC,
                    expectedEffectiveOn = staleDate,
                )
            val result = repository.saveNextRevision(command)
            check(result is AppResult.Failure)
            assertEquals(AppResult.Success(emptyList<Composition>()), repository.getAll(owner))
        }

    private suspend fun seedActivity(
        id: String,
        userId: UserId,
    ) {
        database.activityDao().upsert(ActivityEntity(id, userId.value, null, id, null, false, sync))
    }

    private fun onDemand(sourceId: String): CompositionPlacement =
        CompositionPlacement("placement-$sourceId", ExecutableKind.ACTIVITY, sourceId, null, null, null, null, null)
}
