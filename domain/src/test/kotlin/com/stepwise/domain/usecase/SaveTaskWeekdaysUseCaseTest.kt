package com.stepwise.domain.usecase

import com.stepwise.core.common.AppResult
import com.stepwise.core.common.FakeClock
import com.stepwise.core.common.FakeIdGenerator
import com.stepwise.core.model.UserId
import com.stepwise.domain.fake.DirectCompositionBatchTransaction
import com.stepwise.domain.fake.FakeActivityRepository
import com.stepwise.domain.fake.FakeGoalRepository
import com.stepwise.domain.fake.FakeHabitRepository
import com.stepwise.domain.fake.FakeLifeAreaRepository
import com.stepwise.domain.fake.FakeProjectRepository
import com.stepwise.domain.fake.FakeRecurrenceOccurrenceRepository
import com.stepwise.domain.fake.FakeRecurrenceRuleRepository
import com.stepwise.domain.fake.FakeTaskRepository
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.DayOfWeek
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
}
