package com.stepwise.feature.progress

import com.stepwise.core.calculation.PeriodRange
import com.stepwise.core.model.ExecutableKind
import com.stepwise.core.model.GoalId
import com.stepwise.core.model.PlanAgenda
import com.stepwise.core.model.Task
import com.stepwise.core.model.TaskStatus
import com.stepwise.domain.usecase.LifeBalanceOverview
import com.stepwise.domain.usecase.PeriodExecution
import kotlin.math.roundToInt

internal data class WeekReport(
    val period: PeriodRange,
    val execution: PeriodExecution?,
    val scheduledCount: Int,
    val plannedMinutes: Int?,
    val recordedMinutes: Int?,
    val mostTime: List<String>,
    val goalsWithWork: Int,
    val activeGoals: Int,
)

internal fun weekReport(
    overview: LifeBalanceOverview,
    agenda: PlanAgenda,
    tasks: List<Task>,
    activeGoals: Set<GoalId>,
): WeekReport {
    val items = agenda.days.flatMap { it.items }
    val byId = tasks.associateBy { it.id.value }
    val scheduled = items.filter { it.sourceType == ExecutableKind.TASK }
    val durations = scheduled.mapNotNull { byId[it.sourceId]?.durationMinutes }
    val goalsWithWork =
        scheduled
            .filter { it.taskStatus == TaskStatus.DONE || it.taskStatus == TaskStatus.PARTIAL }
            .mapNotNull { byId[it.sourceId]?.goalId }
            .intersect(activeGoals)
    val named = overview.areas.filter { it.lifeArea != null && (it.attentionMinutes ?: 0.0) > 0.0 }
    val peak = named.maxOfOrNull { it.attentionMinutes ?: 0.0 }
    return WeekReport(
        period = overview.period,
        execution = overview.execution,
        scheduledCount = items.size,
        plannedMinutes = durations.takeIf { it.isNotEmpty() }?.sum(),
        recordedMinutes = overview.recordedMinutes?.roundToInt(),
        mostTime = named.filter { it.attentionMinutes == peak }.mapNotNull { it.lifeArea?.name },
        goalsWithWork = goalsWithWork.size,
        activeGoals = activeGoals.size,
    )
}
