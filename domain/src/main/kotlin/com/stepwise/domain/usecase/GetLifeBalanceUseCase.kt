package com.stepwise.domain.usecase

import com.stepwise.core.calculation.PeriodRange
import com.stepwise.core.calculation.activityStats
import com.stepwise.core.calculation.lifeAreaAttention
import com.stepwise.core.calculation.sessionsExcludedFromCount
import com.stepwise.core.common.AppResult
import com.stepwise.core.model.Activity
import com.stepwise.core.model.ExecutableKind
import com.stepwise.core.model.ExecutionStatus
import com.stepwise.core.model.Habit
import com.stepwise.core.model.LifeArea
import com.stepwise.core.model.LifeAreaId
import com.stepwise.core.model.MetricId
import com.stepwise.core.model.Session
import com.stepwise.core.model.SessionId
import com.stepwise.core.model.SessionMetricValue
import com.stepwise.core.model.Task
import com.stepwise.core.model.UserId
import com.stepwise.domain.repository.ActivityRepository
import com.stepwise.domain.repository.HabitRepository
import com.stepwise.domain.repository.LifeAreaRepository
import com.stepwise.domain.repository.MetricRepository
import com.stepwise.domain.repository.SessionRepository
import com.stepwise.domain.repository.TaskRepository
import kotlinx.coroutines.flow.first

/**
 * One Life Area's (or, with [lifeArea] `null`, the Unmapped bucket's) Attention/Execution/Trend
 * figures. Deliberately does NOT carry Goal Progress - that's `GetLifePlanOverviewUseCase`'s own
 * reactive `LifeAreaOverview.goalCounts`, already shown on the same screen; an earlier draft had
 * this Use Case re-fetch `GetLifePlanOverviewUseCase` a second time purely to duplicate that same
 * number into fields nothing read, caught at this task's checkpoint review and removed (see
 * `CALCULATION_ENGINE.md`'s "Life Balance" section).
 */
data class LifeAreaBalance(
    val lifeArea: LifeArea?,
    val attentionMinutes: Double?,
    val sessionCount: Int,
    val executionRate: Double?,
    val attentionTrendPercent: Double?,
)

data class LifeBalanceOverview(
    val period: PeriodRange,
    val areas: List<LifeAreaBalance>,
    val execution: PeriodExecution? = null,
    val recordedMinutes: Double? = null,
)

data class PeriodExecution(
    val rate: Double?,
    val trend: Double?,
    val counts: Map<ExecutionStatus, Int>,
)

private data class EnrichedSession(
    val session: Session,
    val metricValues: List<SessionMetricValue>,
)

private data class LifeBalanceContext(
    val durationMetricId: MetricId?,
    val currentGrouped: Map<LifeAreaId?, List<EnrichedSession>>,
    val previousGrouped: Map<LifeAreaId?, List<EnrichedSession>>,
    val lifeAreas: List<LifeArea>,
)

/**
 * Descriptive analytics per Life Area (`/ROADMAP.md` DEV-022, checkpoint) — full derivation in
 * `CALCULATION_ENGINE.md`'s "Life Balance" section. Deliberately never reads
 * [com.stepwise.domain.repository.GoalActivityLinkRepository]: every source (Activity/Habit/
 * Task) carries its own single, direct Life Area attribution, so grouping Sessions by that
 * attribution directly — never through the many-to-many Goal-Activity link table — rules out
 * the one-Session-fans-out-across-several-rows shape DEV-019's own CRITICAL SQL bug already
 * taught this project to watch for, by construction rather than by a dedup step after the fact.
 *
 * A one-shot `suspend fun`, not a reactive `Flow`, unlike its sibling
 * [GetLifePlanOverviewUseCase] on the same screen — disclosed in `CALCULATION_ENGINE.md` as a
 * deliberate scope limitation (making this one reactive too would mean a reactive-Flow-wrapping-
 * a-suspend-metric-value-fetch shape this codebase has no precedent for yet), not a silent gap.
 */
@Suppress("LongParameterList") // One repository per entity this aggregation reads.
class GetLifeBalanceUseCase(
    private val sessionRepository: SessionRepository,
    private val activityRepository: ActivityRepository,
    private val habitRepository: HabitRepository,
    private val taskRepository: TaskRepository,
    private val lifeAreaRepository: LifeAreaRepository,
    private val metricRepository: MetricRepository,
) {
    suspend fun execute(
        userId: UserId,
        period: PeriodRange,
    ): AppResult<LifeBalanceOverview> {
        val contextResult = loadContext(userId, period)
        if (contextResult is AppResult.Failure) return contextResult
        check(contextResult is AppResult.Success)
        val context = contextResult.value
        val balances = context.lifeAreas.map { area -> buildAreaBalance(area, context) }
        // Archived areas stay hidden in the breakdown, but their recorded time still belongs to the week.
        val durations =
            context.currentGrouped.values
                .flatten()
                .durationMinutesReadings(context.durationMetricId)
        return AppResult.Success(
            LifeBalanceOverview(
                period,
                balances + buildUnmappedBalance(context),
                context.periodExecution(),
                recordedMinutes = durations.takeIf { it.isNotEmpty() }?.sum(),
            ),
        )
    }

    private suspend fun loadContext(
        userId: UserId,
        period: PeriodRange,
    ): AppResult<LifeBalanceContext> {
        val lifeAreaIndex =
            buildLifeAreaIndex(
                activityRepository.observeAll(userId).first(),
                habitRepository.observeAll(userId).first(),
                taskRepository.observeAll(userId).first(),
            )
        val allMetrics = metricRepository.observeAll().first()
        val durationMetric = allMetrics.firstOrNull { it.key == DURATION_MINUTES_METRIC_KEY }
        val durationMetricId = durationMetric?.id
        val allSessions = sessionRepository.observeAll(userId).first()
        val current = allSessions.filter { it.date in period }
        val previousPeriod = period.previous()
        val previous = if (previousPeriod == null) emptyList() else allSessions.filter { it.date in previousPeriod }
        val ids = (current + previous).map { it.id }.toSet()

        return sessionRepository.getMetricValuesForSessions(userId, ids).map { values ->
            LifeBalanceContext(
                durationMetricId = durationMetricId,
                currentGrouped = enrich(current, values).groupBy { it.lifeAreaId(lifeAreaIndex) },
                previousGrouped = enrich(previous, values).groupBy { it.lifeAreaId(lifeAreaIndex) },
                lifeAreas = lifeAreaRepository.observeAll(userId).first().filterNot { it.archived },
            )
        }
    }

    private fun enrich(
        sessions: List<Session>,
        values: Map<SessionId, List<SessionMetricValue>>,
    ): List<EnrichedSession> = sessions.map { EnrichedSession(it, values[it.id].orEmpty()) }

    private fun buildAreaBalance(
        area: LifeArea,
        context: LifeBalanceContext,
    ): LifeAreaBalance =
        balanceFrom(
            lifeArea = area,
            current = context.currentGrouped[area.id].orEmpty(),
            previous = context.previousGrouped[area.id].orEmpty(),
            durationMetricId = context.durationMetricId,
        )

    private fun buildUnmappedBalance(context: LifeBalanceContext): List<LifeAreaBalance> {
        val current = context.currentGrouped[null].orEmpty()
        val previous = context.previousGrouped[null].orEmpty()
        if (current.isEmpty() && previous.isEmpty()) return emptyList()
        val unmapped =
            balanceFrom(
                lifeArea = null,
                current = current,
                previous = previous,
                durationMetricId = context.durationMetricId,
            )
        return listOf(unmapped)
    }
}

// Each session belongs to exactly one bucket. Rate the sessions themselves so a small
// area cannot outweigh a larger one, and include unmapped and historically archived sources.
private fun LifeBalanceContext.periodExecution(): PeriodExecution? {
    val current = currentGrouped.values.flatten().map { it.toStatsInput() }
    val counts = current.groupingBy { it.status }.eachCount() - sessionsExcludedFromCount
    if (counts.isEmpty()) return null
    val previous = previousGrouped.values.flatten().map { it.toStatsInput() }
    val stats = activityStats(current, previous)
    return PeriodExecution(stats.executionRate, stats.trend, counts)
}

private fun balanceFrom(
    lifeArea: LifeArea?,
    current: List<EnrichedSession>,
    previous: List<EnrichedSession>,
    durationMetricId: MetricId?,
): LifeAreaBalance {
    val stats = activityStats(current.map { it.toStatsInput() }, previous.map { it.toStatsInput() })
    val attention =
        lifeAreaAttention(
            currentDurationMinutes = current.durationMinutesReadings(durationMetricId),
            currentSessionCount = stats.sessionCount,
            previousDurationMinutes = previous.durationMinutesReadings(durationMetricId),
        )
    return LifeAreaBalance(
        lifeArea = lifeArea,
        attentionMinutes = attention.attentionMinutes,
        sessionCount = attention.sessionCount,
        executionRate = stats.executionRate,
        attentionTrendPercent = attention.attentionTrendPercent,
    )
}

private fun EnrichedSession.toStatsInput() = session.toStatsInput(metricValues)

private fun EnrichedSession.lifeAreaId(index: Map<Pair<ExecutableKind, String>, LifeAreaId?>): LifeAreaId? =
    index[session.sourceType to session.sourceId]

private fun List<EnrichedSession>.durationMinutesReadings(durationMetricId: MetricId?): List<Double> {
    if (durationMetricId == null) return emptyList()
    return mapNotNull { enriched ->
        val matching =
            enriched.metricValues.filter { value ->
                value.metricId == durationMetricId &&
                    !(
                        enriched.session.sourceType == ExecutableKind.ACTIVITY &&
                            value.hasPlannedDurationOnly(durationMetricId)
                    )
            }
        if (matching.isEmpty()) null else matching.sumOf { it.actualValue }
    }
}

private fun buildLifeAreaIndex(
    activities: List<Activity>,
    habits: List<Habit>,
    tasks: List<Task>,
): Map<Pair<ExecutableKind, String>, LifeAreaId?> {
    val activityAreaById = activities.associate { it.id.value to it.lifeAreaId }
    val index = mutableMapOf<Pair<ExecutableKind, String>, LifeAreaId?>()
    activities.forEach { index[ExecutableKind.ACTIVITY to it.id.value] = it.lifeAreaId }
    habits.forEach { habit ->
        index[ExecutableKind.HABIT to habit.id.value] = habit.activityId?.let { activityAreaById[it.value] }
    }
    tasks.forEach { index[ExecutableKind.TASK to it.id.value] = it.lifeAreaId }
    return index
}
