package com.stepwise.feature.progress

import com.stepwise.core.calculation.PeriodRange
import com.stepwise.core.model.ExecutableKind
import com.stepwise.core.model.GoalId
import com.stepwise.core.model.PlanAgenda
import com.stepwise.core.model.PlanDay
import com.stepwise.core.model.SyncMetadata
import com.stepwise.core.model.Task
import com.stepwise.core.model.TaskId
import com.stepwise.core.model.TaskStatus
import com.stepwise.core.model.TodayItem
import com.stepwise.core.model.TodayItemKind
import com.stepwise.core.model.UserId
import com.stepwise.domain.usecase.LifeBalanceOverview
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class WeekReportTest {
    private val date = LocalDate(2026, 12, 31)
    private val week = PeriodRange.week(date)
    private val range = checkNotNull(week.start)..week.end
    private val goal = GoalId("health")

    @Test
    fun `two occurrences count twice for time and once for their active goal across New Year`() {
        val task = scheduledTask()
        val first =
            TodayItem(
                kind = TodayItemKind.TASK,
                sourceType = ExecutableKind.TASK,
                sourceId = task.id.value,
                title = task.title,
                date = date,
                time = null,
                isCompleted = false,
                goalImpactScore = null,
                recurrenceRuleId = null,
                occurrenceDate = null,
                taskStatus = TaskStatus.PARTIAL,
            )
        val next = LocalDate(2027, 1, 1)
        val days =
            listOf(
                PlanDay(date, listOf(first)),
                PlanDay(next, listOf(first.copy(date = next, taskStatus = TaskStatus.DONE, isCompleted = true))),
            )
        val report =
            weekReport(
                LifeBalanceOverview(week, emptyList(), recordedMinutes = 18.0),
                PlanAgenda(range, days),
                listOf(task),
                setOf(goal, GoalId("work")),
            )
        assertEquals(2, report.scheduledCount)
        assertEquals(60, report.plannedMinutes)
        assertEquals(18, report.recordedMinutes)
        assertEquals(1, report.goalsWithWork)
        assertEquals(2, report.activeGoals)
    }

    @Test
    fun `an empty plan does not fabricate durations or results`() {
        val report =
            weekReport(
                LifeBalanceOverview(week, emptyList()),
                PlanAgenda(range, emptyList()),
                listOf(scheduledTask()),
                setOf(goal),
            )
        assertNull(report.plannedMinutes)
        assertNull(report.recordedMinutes)
        assertNull(report.execution)
        assertEquals(0, report.goalsWithWork)
    }

    private fun scheduledTask(): Task {
        val now = LocalDateTime(2026, 12, 31, 12, 0).toInstant(TimeZone.UTC)
        return Task(
            id = TaskId("walk"),
            userId = UserId("owner"),
            goalId = goal,
            projectId = null,
            lifeAreaId = null,
            title = "Walk",
            date = date,
            time = null,
            deadline = null,
            durationMinutes = 30,
            priority = null,
            reminderId = null,
            metricId = null,
            plannedResult = null,
            goalImpactScore = null,
            archived = false,
            createdAt = now,
            sync = SyncMetadata(updatedAt = now, version = 1, deletedAt = null),
        )
    }
}
