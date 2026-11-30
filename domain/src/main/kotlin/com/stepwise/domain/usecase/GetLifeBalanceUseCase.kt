package com.stepwise.domain.usecase

import com.stepwise.core.calculation.PeriodRange
import com.stepwise.core.calculation.activityStats
import com.stepwise.core.calculation.lifeAreaAttention
import com.stepwise.core.common.AppResult
import com.stepwise.core.model.Activity
import com.stepwise.core.model.ExecutableKind
import com.stepwise.core.model.Habit
import com.stepwise.core.model.LifeArea
import com.stepwise.core.model.LifeAreaId
import com.stepwise.core.model.MetricId
import com.stepwise.core.model.Session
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

private const val DURATION_MINUTES_METRIC_KEY = "duration_minutes"

/** One Life Area's (or, with [lifeArea] `null`, the Unmapped bucket's) Life Balance figures. */
data class LifeAreaBalance(
    val lifeArea: LifeArea?,
    val attentionMinutes: Double?,
    val sessionCount: Int,
    val executionRate: Double?,
    val attentionTrendPercent: Double?,
    val goalsProgressing: Int,
    val goalsTotal: Int,
)

data class LifeBalanceOverview(
    val period: PeriodRange,
    val areas: List<LifeAreaBalance>,
)

private data class EnrichedSession(
    val session: Session,
    val metricValues: List<SessionMetricValue>,
)

private data class LifeBalanceContext(
    val durationMetricId: MetricId?,
    val currentGrouped: Map<LifeAreaId?, List<EnrichedSession>>,
    val previousGrouped: Map<LifeAreaId?, List<EnrichedSession>>,
    val goalCountsByArea: Map<LifeAreaId, GoalCountsByStatus>,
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
    private val getLifePlanOverviewUseCase: GetLifePlanOverviewUseCase,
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
        return AppResult.Success(LifeBalanceOverview(period, balances + buildUnmappedBalance(context)))
    }

    // One AppResult-chaining expression, not a block of early-return failure checks - detekt's
    // ReturnCount already caught a case of exactly this shape once (AppResult.andThen's own KDoc
    // cites DEV-008's SyncEngine.pushProgressAffecting), and three sequential fallible steps here
    // (enrich current, enrich previous, read the overview) would have repeated it.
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
        val previousPeriod = period.previous()
        val previousSessions = previousPeriod?.let { prev -> allSessions.filter { it.date in prev } } ?: emptyList()

        return enrich(allSessions.filter { it.date in period }).andThen { current ->
            enrich(previousSessions).andThen { previous ->
                getLifePlanOverviewUseCase.execute(userId).first().map { overview ->
                    LifeBalanceContext(
                        durationMetricId = durationMetricId,
                        currentGrouped = current.groupBy { it.lifeAreaId(lifeAreaIndex) },
                        previousGrouped = previous.groupBy { it.lifeAreaId(lifeAreaIndex) },
                        goalCountsByArea = overview.areas.associate { it.lifeArea.id to it.goalCounts },
                        lifeAreas = lifeAreaRepository.observeAll(userId).first().filterNot { it.archived },
                    )
                }
            }
        }
    }

    private suspend fun enrich(sessions: List<Session>): AppResult<List<EnrichedSession>> {
        val enriched = mutableListOf<EnrichedSession>()
        for (session in sessions) {
            val result = sessionRepository.getMetricValuesForSession(session.id)
            if (result is AppResult.Failure) return result
            check(result is AppResult.Success)
            enriched += EnrichedSession(session, result.value)
        }
        return AppResult.Success(enriched)
    }

    private fun buildAreaBalance(
        area: LifeArea,
        context: LifeBalanceContext,
    ): LifeAreaBalance =
        balanceFrom(
            lifeArea = area,
            current = context.currentGrouped[area.id].orEmpty(),
            previous = context.previousGrouped[area.id].orEmpty(),
            durationMetricId = context.durationMetricId,
            goalCounts = context.goalCountsByArea[area.id],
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
                goalCounts = null,
            )
        return listOf(unmapped)
    }
}

// goalsProgressing/goalsTotal collapsed into one GoalCountsByStatus? parameter rather than two
// Int ones - detekt's LongParameterList flagged this function at 6 params; see
// GetLifeBalanceUseCaseTest's own seedSession fix in the same vein (DEV-022 CI iteration).
private fun balanceFrom(
    lifeArea: LifeArea?,
    current: List<EnrichedSession>,
    previous: List<EnrichedSession>,
    durationMetricId: MetricId?,
    goalCounts: GoalCountsByStatus?,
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
        goalsProgressing = goalCounts?.active ?: 0,
        goalsTotal = (goalCounts?.active ?: 0) + (goalCounts?.paused ?: 0) + (goalCounts?.completed ?: 0),
    )
}

private fun EnrichedSession.toStatsInput() = session.toStatsInput(metricValues)

private fun EnrichedSession.lifeAreaId(index: Map<Pair<ExecutableKind, String>, LifeAreaId?>): LifeAreaId? =
    index[session.sourceType to session.sourceId]

private fun List<EnrichedSession>.durationMinutesReadings(durationMetricId: MetricId?): List<Double> {
    if (durationMetricId == null) return emptyList()
    return mapNotNull { enriched ->
        val matching = enriched.metricValues.filter { it.metricId == durationMetricId }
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
