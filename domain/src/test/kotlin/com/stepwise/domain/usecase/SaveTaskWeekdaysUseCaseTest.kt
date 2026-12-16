package com.stepwise.domain.usecase

import com.stepwise.core.common.AppResult
import com.stepwise.core.common.DomainEventBusImpl
import com.stepwise.core.common.FakeClock
import com.stepwise.core.common.FakeIdGenerator
import com.stepwise.core.model.RecurrencePattern
import com.stepwise.core.model.TaskStep
import com.stepwise.core.model.UserId
import com.stepwise.domain.fake.DirectCompositionBatchTransaction
import com.stepwise.domain.fake.FakeActivityRepository
import com.stepwise.domain.fake.FakeGoalRepository
import com.stepwise.domain.fake.FakeHabitRepository
import com.stepwise.domain.fake.FakeLifeAreaRepository
import com.stepwise.domain.fake.FakeProjectRepository
import com.stepwise.domain.fake.FakeRecurrenceOccurrenceRepository
import com.stepwise.domain.fake.FakeRecurrenceRuleRepository
import com.stepwise.domain.fake.FakeSessionRepository
import com.stepwise.domain.fake.FakeTaskRepository
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

private val OWNER = UserId("owner-1")
private val NOW = LocalDateTime(2026, 11, 16, 12, 0).toInstant(TimeZone.UTC)

/**
 * Adversarial review of the FB-W-era Codex batch found that [SaveTaskWeekdaysUseCase.edit]
 * re-resolved "the current rule" fresh on every call with no check that the caller's own view of
 * it was still current - a second concurrent edit (two open editors on one device, or two
 * offline devices) could silently discard the first edit, or mint two simultaneously-active
 * unbounded weekly rules on the same Task. This file pins down the fix: an optimistic-concurrency
 * guard comparing the caller's `expectedCurrentRuleId` against what is actually current now.
 */
class SaveTaskWeekdaysUseCaseTest {
    private val taskRepository = FakeTaskRepository()
    private val recurrenceRuleRepository = FakeRecurrenceRuleRepository()
    private val recurrenceOccurrenceRepository = FakeRecurrenceOccurrenceRepository()
    private val idGenerator = FakeIdGenerator()
    private val clock = FakeClock(NOW)
    private val createTaskUseCase =
        CreateTaskUseCase(
            taskRepository,
            FakeGoalRepository(),
            FakeProjectRepository(),
            FakeLifeAreaRepository(),
            idGenerator,
            clock,
        )
    private val editTaskUseCase =
        EditTaskUseCase(
            taskRepository,
            FakeGoalRepository(),
            FakeProjectRepository(),
            FakeLifeAreaRepository(),
            clock,
            DirectCompositionBatchTransaction,
            recurrenceRuleRepository,
        )
    private val weekdays =
        SaveTaskWeekdaysUseCase(
            taskRepository,
            recurrenceRuleRepository,
            recurrenceOccurrenceRepository,
            createTaskUseCase,
            editTaskUseCase,
            CreateRecurrenceRuleUseCase(
                taskRepository,
                FakeActivityRepository(),
                FakeHabitRepository(),
                recurrenceRuleRepository,
                idGenerator,
                clock,
            ),
            DirectCompositionBatchTransaction,
            clock,
        )

    @Test
    fun `a concurrent edit based on a stale rule id is rejected instead of silently replacing the new rule`() =
        runTest {
            val zone = TimeZone.UTC
            val created =
                weekdays.create(
                    CreateTaskCommand(userId = OWNER, title = "Gym"),
                    setOf(DayOfWeek.MONDAY, DayOfWeek.WEDNESDAY),
                    zone,
                )
            val task = (created as AppResult.Success).value
            val original = recurrenceRuleRepository.observeAll(OWNER).first().single()

            // Caller A (e.g. a first open editor) edits based on the rule it originally loaded.
            val afterA =
                weekdays.edit(
                    EditTaskCommand(userId = OWNER, taskId = task.id),
                    setOf(DayOfWeek.MONDAY, DayOfWeek.THURSDAY),
                    zone,
                    original.id.value,
                )
            assertTrue(afterA is AppResult.Success, "Caller A's edit, based on the current rule, should succeed")
            val afterARule = recurrenceRuleRepository.observeAll(OWNER).first().maxBy { it.startsOn }

            // Caller B (e.g. a second open editor, or a second offline device) never saw A's
            // change and still believes `original` is current - its edit must be rejected, not
            // silently applied on top of A's already-saved rule.
            val afterB =
                weekdays.edit(
                    EditTaskCommand(userId = OWNER, taskId = task.id),
                    setOf(DayOfWeek.MONDAY),
                    zone,
                    original.id.value,
                )
            assertTrue(afterB is AppResult.Failure, "Caller B's stale edit must be rejected, not applied")

            val finalRules = recurrenceRuleRepository.observeAll(OWNER).first().filter { !it.sync.isDeleted }
            assertEquals(2, finalRules.size, "exactly A's bounded old rule + its new rule, never a third from B")
            val current = finalRules.maxBy { it.startsOn }
            assertEquals(afterARule.pattern, current.pattern, "B's pattern must never have been written")
        }

    @Test
    fun `a saved checklist keeps its identity and today's steps when future weekdays differ`() =
        runTest {
            val today = LocalDate(2026, 11, 16)
            val routine =
                CreateTaskCommand(
                    userId = OWNER,
                    title = "Workout",
                    date = today,
                    steps = listOf(TaskStep("stretch", "Stretch"), TaskStep("walk", "Walk")),
                )
            val task = (createTaskUseCase.execute(routine) as AppResult.Success).value
            val tuesday = setOf(DayOfWeek.TUESDAY)
            val wednesday = setOf(DayOfWeek.WEDNESDAY)
            val saved =
                weekdays.edit(
                    EditTaskCommand(userId = OWNER, taskId = task.id),
                    tuesday + wednesday,
                    TimeZone.UTC,
                    expectedCurrentRuleId = null,
                    stepWeekdays = mapOf("stretch" to tuesday, "walk" to wednesday),
                ) as AppResult.Success

            assertEquals(task.id, saved.value.id)
            assertEquals(today, saved.value.date)
            assertEquals(
                listOf("stretch", "walk"),
                saved.value
                    .forChecklistDay(today)
                    .steps
                    .map(TaskStep::id),
            )
            assertEquals(
                listOf("stretch"),
                saved.value
                    .forChecklistDay(LocalDate(2026, 11, 17))
                    .steps
                    .map(TaskStep::id),
            )
            assertEquals(
                listOf("walk"),
                saved.value
                    .forChecklistDay(LocalDate(2026, 11, 18))
                    .steps
                    .map(TaskStep::id),
            )
        }

    // Logic review (HIGH): the only previous coverage of "schedule changes preserve independent
    // daily checklist marks" (TaskChecklistCompletionTest) hand-constructed the two RecurrenceRule
    // rows directly and never called this use case's own edit()/applyScheduleEdit()/
    // replaceFutureRule() cutover math at all. This pins the real call path.
    @Test
    fun `narrowing the weekly schedule preserves an already-checked day's checklist marks`() =
        runTest {
            val zone = TimeZone.UTC
            val sessionRepository = FakeSessionRepository()
            val domainEventBus = DomainEventBusImpl()
            val setStep =
                SetTaskStepCheckedUseCase(
                    taskRepository,
                    recurrenceRuleRepository,
                    sessionRepository,
                    DirectCompositionBatchTransaction,
                    CompleteOccurrenceUseCase(
                        metricResolver =
                            MetricResolver(taskRepository, FakeActivityRepository(), FakeHabitRepository()),
                        recurrenceRuleRepository = recurrenceRuleRepository,
                        recurrenceOccurrenceRepository = recurrenceOccurrenceRepository,
                        sessionRepository = sessionRepository,
                        taskRepository = taskRepository,
                        idGenerator = idGenerator,
                        clock = clock,
                        domainEventBus = domainEventBus,
                    ),
                    clock,
                    domainEventBus,
                    recurrenceOccurrenceRepository,
                    DeleteSessionUseCase(sessionRepository, clock, domainEventBus),
                )
            val command =
                CreateTaskCommand(userId = OWNER, title = "Water plants", steps = listOf(TaskStep("water", "Water")))
            val created = weekdays.create(command, setOf(DayOfWeek.MONDAY, DayOfWeek.WEDNESDAY), zone)
            val task = (created as AppResult.Success).value
            val today = clock.todayIn(zone)
            val originalRule = recurrenceRuleRepository.observeAll(OWNER).first().single { !it.sync.isDeleted }

            val checked = setStep.execute(OWNER, task.id, "water", true, zone, today)
            assertTrue(checked is AppResult.Success, "checking today's only step should succeed")

            // A real cutover via the use case's own edit path, not a hand-rolled rule swap.
            val edited =
                weekdays.edit(
                    EditTaskCommand(userId = OWNER, taskId = task.id),
                    setOf(DayOfWeek.WEDNESDAY),
                    zone,
                    originalRule.id.value,
                )
            assertTrue(edited is AppResult.Success, "narrowing an active weekly schedule should succeed")

            val reloaded = taskRepository.observeAll(OWNER).first().single()
            assertEquals(setOf("water"), reloaded.stepChecksByDate[today], "today's own mark must survive the cutover")
            val todaysStep = reloaded.forChecklistDay(today).steps.single()
            assertTrue(todaysStep.checked)

            val rules = recurrenceRuleRepository.observeAll(OWNER).first().filter { !it.sync.isDeleted }
            assertEquals(2, rules.size, "the old bounded rule plus its narrower replacement, never a third")
            val oldRule = rules.single { it.id == originalRule.id }
            assertEquals(today, oldRule.endsOn, "the old Mon+Wed rule must end the day before the cutover")
            val newRule = rules.single { it.id != originalRule.id }
            assertEquals(setOf(DayOfWeek.WEDNESDAY), (newRule.pattern as RecurrencePattern.Weekly).daysOfWeek)
        }
}
