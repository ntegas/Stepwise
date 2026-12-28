package com.stepwise.core.calculation

import com.stepwise.core.model.ExecutionStatus

/**
 * One qualifying Session's contribution to [activityStats] - a Session the caller already
 * filtered to one source (`ExecutableKind`/`sourceId`) and one [PeriodRange]. [plannedValue]/
 * [actualValue] are that Session's own linked `SessionMetricValue` totals (summed first if a
 * Session carries more than one metric, per `CALCULATION_ENGINE.md`).
 */
data class ActivityStatsSessionInput(
    val status: ExecutionStatus,
    val plannedValue: Double?,
    val actualValue: Double?,
)

/**
 * Planned/actual totals, session count, and Execution Rate for one source over one period
 * (`CALCULATION_ENGINE.md`'s "Activity/Habit/Task period statistics"). [trend] is this period's
 * [executionRate] minus the immediately preceding period's, `null` when either side has nothing
 * to rate.
 */
data class ActivityStats(
    val plannedTotal: Double,
    val actualTotal: Double,
    val sessionCount: Int,
    val executionRate: Double?,
    val trend: Double?,
)

/**
 * [currentPeriod]/[previousPeriod] are both already filtered to one source and their own
 * [PeriodRange] by the caller (`:domain`'s `GetActivityStatsUseCase`) - this function only
 * aggregates, never queries. `CANCELLED`/`IN_PROGRESS` Sessions are excluded from
 * [ActivityStats.sessionCount] (matching [executionRate]'s own denominator rule - see
 * [ExecutionRateInput]'s own exclusion set) but are NOT excluded from plannedTotal/actualTotal -
 * CALCULATION_ENGINE.md's "Activity/Habit/Task period statistics" only says to exclude them from
 * the count, and e.g. a cancelled Session can still carry a `plannedValue` set before it was
 * cancelled, which the totals correctly still sum.
 *
 * **`IN_PROGRESS` exclusion added at DEV-026 review (architecture reviewer, MEDIUM)**: this
 * function's own `sessionCount` only ever excluded `CANCELLED` before a real `IN_PROGRESS`
 * Session could exist (Timer, DEV-026) - a still-running, unfinished Timer attempt was counted
 * in a period's displayed session total the moment one was started, the same "an unfinished
 * attempt isn't yet a fact to count" gap [GetTodayAgendaUseCase]'s own `isCompleted` fix closed
 * for a different read model. **`RESCHEDULED` is not excluded here even though it's also part of
 * [executionRate]'s denominator exclusion set** - that mismatch predates this task (DEV-010/017),
 * is not something DEV-026 exposes or worsens, and is left as disclosed `/PROJECT_STATE.md`
 * VERIFICATION DEBT rather than silently expanded into here.
 */
fun activityStats(
    currentPeriod: List<ActivityStatsSessionInput>,
    previousPeriod: List<ActivityStatsSessionInput>,
): ActivityStats {
    val currentRate = executionRate(currentPeriod.map { it.toExecutionRateInput() })
    val previousRate = executionRate(previousPeriod.map { it.toExecutionRateInput() })
    return ActivityStats(
        plannedTotal = currentPeriod.sumOf { it.plannedValue ?: 0.0 },
        actualTotal = currentPeriod.sumOf { it.actualValue ?: 0.0 },
        sessionCount = currentPeriod.count { it.status !in sessionsExcludedFromCount },
        executionRate = currentRate,
        trend = if (currentRate == null || previousRate == null) null else currentRate - previousRate,
    )
}

/**
 * A Session whose status means "never actually happened or still happening" - shared by
 * [activityStats]'s own `sessionCount` and `GetLifetimePracticeHoursUseCase` (`:domain`), rather
 * than each independently re-declaring the same two-value set (FB-W10 architecture review,
 * MEDIUM: a third copy of this exact literal had drifted in next to a already-disclosed
 * `RESCHEDULED` mismatch between this file and [ExecutionRateInput]'s own exclusion set -
 * `/PROJECT_STATE.md`'s own DEV-021 entry). Deliberately narrower than that mismatch: `MISSED`/
 * `RESCHEDULED` are not added here, since unlike [executionRate]'s own denominator this set's
 * only other consumer (lifetime duration) doesn't need them explicitly excluded -
 * [MetricResolver.resolveMerged] (`:domain`) already guarantees a Session can carry a live
 * `duration_minutes` value only while `DONE`/`PARTIAL`, so broadening this set would be dead
 * code for that caller, not a real fix to the `RESCHEDULED` question itself.
 */
val sessionsExcludedFromCount = setOf(ExecutionStatus.CANCELLED, ExecutionStatus.IN_PROGRESS)

private fun ActivityStatsSessionInput.toExecutionRateInput() =
    ExecutionRateInput(status = status, plannedValue = plannedValue, actualValue = actualValue)
