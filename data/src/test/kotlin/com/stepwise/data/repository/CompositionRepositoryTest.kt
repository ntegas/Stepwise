package com.stepwise.data.repository

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.stepwise.core.common.AppError
import com.stepwise.core.common.AppResult
import com.stepwise.core.common.DomainEventBusImpl
import com.stepwise.core.common.FakeClock
import com.stepwise.core.common.FakeIdGenerator
import com.stepwise.core.common.plusDays
import com.stepwise.core.database.ActivityEntity
import com.stepwise.core.database.RecurrenceRuleEntity
import com.stepwise.core.database.StepwiseDatabase
import com.stepwise.core.database.SyncColumns
import com.stepwise.core.model.ActivityId
import com.stepwise.core.model.Composition
import com.stepwise.core.model.CompositionKind
import com.stepwise.core.model.CompositionPlacement
import com.stepwise.core.model.CompositionRevisionAtDate
import com.stepwise.core.model.ExecutableKind
import com.stepwise.core.model.RecurrencePattern
import com.stepwise.core.model.RecurrenceRuleId
import com.stepwise.core.model.UserId
import com.stepwise.core.model.occurrenceDatesIn
import com.stepwise.domain.repository.SaveCompositionRevisionCommand
import com.stepwise.domain.usecase.CreateActivityUseCase
import com.stepwise.domain.usecase.SaveRoutineCommand
import com.stepwise.domain.usecase.SaveRoutineUseCase
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.DayOfWeek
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

    @Test
    fun `a failed routine save rolls back newly named steps and a retry writes the step once`() =
        runTest {
            seedActivity("foreign", other)
            val activityRepository = ActivityRepositoryImpl(database.activityDao())
            val createActivity =
                CreateActivityUseCase(
                    activityRepository,
                    LifeAreaRepositoryImpl(database.lifeAreaDao()),
                    FakeIdGenerator("new-step"),
                    FakeClock(now),
                )
            val transaction = RoomCompositionBatchTransaction(database)
            val saveRoutine = SaveRoutineUseCase(repository, FakeIdGenerator("routine"), DomainEventBusImpl())
            val draftId = ActivityId("draft-step")
            val start = LocalDate(2026, 12, 6)
            val draft = onDemand(draftId.value).copy(pattern = RecurrencePattern.Daily, startsOn = start)
            val command =
                SaveRoutineCommand(
                    owner,
                    null,
                    "Morning",
                    listOf(draft, onDemand("foreign")),
                    TimeZone.of("Europe/Athens"),
                )
            val names = mapOf(draftId to "Stretch")

            val rejected = saveRoutine.executeWithNewSteps(command, names, createActivity, transaction)
            check(rejected is AppResult.Failure)
            assertTrue(rejected.error is AppError.Auth)
            assertTrue(activityRepository.observeAll(owner).first().isEmpty())
            assertEquals(AppResult.Success(emptyList<Composition>()), repository.getAll(owner))
            assertEquals(listOf("foreign"), activityRepository.observeAll(other).first().map { it.id.value })

            val saved =
                saveRoutine.executeWithNewSteps(
                    command.copy(children = listOf(draft)),
                    names,
                    createActivity,
                    transaction,
                )
            check(saved is AppResult.Success)
            val step = activityRepository.observeAll(owner).first().single()
            assertEquals(ActivityId("new-step-2"), step.id)
            assertEquals("Stretch", step.title)
            assertEquals(start, saved.value.revision.effectiveOn)
            assertEquals(
                draft.copy(id = step.id.value, sourceId = step.id.value),
                saved.value.revision.placements
                    .single(),
            )
            assertEquals(
                AppResult.Success(
                    listOf(Composition(saved.value.id, CompositionKind.ROUTINE, listOf(saved.value.revision))),
                ),
                repository.getAll(owner),
            )
        }

    @Test
    fun `new local routine appears today while edits preserve the first day`() =
        runTest {
            seedActivity("walking", owner)
            val today = LocalDate(2026, 12, 5)
            val tomorrow = LocalDate(2026, 12, 6)
            val child = onDemand("walking").copy(pattern = RecurrencePattern.Daily, startsOn = today)
            val command =
                SaveCompositionRevisionCommand(
                    owner,
                    "morning",
                    CompositionKind.ROUTINE,
                    "Morning",
                    listOf(child),
                    TimeZone.of("Europe/Athens"),
                )
            val saved = repository.saveNextRevision(command)
            check(saved is AppResult.Success)
            assertEquals(today, saved.value.effectiveOn)
            assertEquals(listOf(child), saved.value.placements)
            val edited = repository.saveNextRevision(command.copy(title = "Edited"))
            check(edited is AppResult.Success)
            assertEquals(tomorrow, edited.value.effectiveOn)
            val original = CompositionRevisionAtDate("morning", CompositionKind.ROUTINE, saved.value)
            val updated = CompositionRevisionAtDate("morning", CompositionKind.ROUTINE, edited.value)
            assertEquals(AppResult.Success(original), repository.getRevisionAtDate(owner, "morning", today))
            assertEquals(AppResult.Success(updated), repository.getRevisionAtDate(owner, "morning", tomorrow))
            assertEquals(AppResult.Success(null), repository.getRevisionAtDate(other, "morning", today))
        }

    @Test
    fun `a different weekday does not publish an empty routine today`() =
        runTest {
            seedActivity("walking", owner)
            val today = LocalDate(2026, 12, 5)
            val tomorrow = LocalDate(2026, 12, 6)
            val pattern = RecurrencePattern.Weekly(setOf(tomorrow.dayOfWeek))
            val child = onDemand("walking").copy(pattern = pattern, startsOn = today)
            val command =
                SaveCompositionRevisionCommand(
                    owner,
                    "weekend",
                    CompositionKind.ROUTINE,
                    "Sunday",
                    listOf(child),
                    TimeZone.of("Europe/Athens"),
                )
            val saved = repository.saveNextRevision(command)
            check(saved is AppResult.Success)
            assertEquals(tomorrow, saved.value.effectiveOn)
            assertEquals(AppResult.Success(null), repository.getRevisionAtDate(owner, "weekend", today))
            val muchLater = today.plusDays(15)
            val later = repository.getRevisionAtDate(owner, "weekend", muchLater)
            check(later is AppResult.Success)
            assertTrue("expected a revision 15 days later, got null", later.value != null)
        }

    @Test
    fun `two weekday-only placements both resolve on their own later weekday`() =
        runTest {
            seedActivity("mondayStep", owner)
            seedActivity("tuesdayStep", owner)
            // Matches the fixed clock (`now`) resolved in Europe/Athens - a Saturday, like
            // neither step's own weekday, the same shape as the real "Steps by day" scenario's
            // Thursday creation day.
            val creationDay = LocalDate(2026, 12, 5)
            check(creationDay.dayOfWeek == DayOfWeek.SATURDAY)
            val mondayChild =
                onDemand("mondayStep").copy(
                    pattern = RecurrencePattern.Weekly(setOf(DayOfWeek.MONDAY)),
                    startsOn = creationDay,
                )
            val tuesdayChild =
                onDemand("tuesdayStep").copy(
                    pattern = RecurrencePattern.Weekly(setOf(DayOfWeek.TUESDAY)),
                    startsOn = creationDay,
                )
            val command =
                SaveCompositionRevisionCommand(
                    owner,
                    "steps",
                    CompositionKind.ROUTINE,
                    "Steps by day",
                    listOf(mondayChild, tuesdayChild),
                    TimeZone.of("Europe/Athens"),
                )
            val saved = repository.saveNextRevision(command)
            check(saved is AppResult.Success)
            assertEquals(creationDay.plusDays(1), saved.value.effectiveOn)
            val nextMonday = creationDay.plusDays(2)
            val nextTuesday = nextMonday.plusDays(1)
            val atMonday = repository.getRevisionAtDate(owner, "steps", nextMonday)
            check(atMonday is AppResult.Success)
            val revisionAtMonday = atMonday.value
            assertTrue("expected a revision for next Monday, got null", revisionAtMonday != null)
            val placements = revisionAtMonday!!.revision.placements
            assertEquals(2, placements.size)
            val mondayOccurs =
                placements.any {
                    it.sourceId == "mondayStep" &&
                        it.pattern
                            ?.occurrenceDatesIn(it.startsOn!!, it.endsOn, nextMonday..nextMonday)
                            ?.isNotEmpty() == true
                }
            val tuesdayOccurs =
                placements.any {
                    it.sourceId == "tuesdayStep" &&
                        it.pattern
                            ?.occurrenceDatesIn(it.startsOn!!, it.endsOn, nextTuesday..nextTuesday)
                            ?.isNotEmpty() == true
                }
            assertTrue("expected mondayStep to occur on $nextMonday, placements=$placements", mondayOccurs)
            assertTrue("expected tuesdayStep to occur on $nextTuesday, placements=$placements", tuesdayOccurs)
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
