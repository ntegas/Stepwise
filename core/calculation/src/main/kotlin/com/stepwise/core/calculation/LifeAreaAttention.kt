package com.stepwise.core.calculation

/**
 * Per-Life-Area Attention (`CALCULATION_ENGINE.md`'s "Life Balance" section) — the one genuinely
 * new Life Balance formula. Execution reuses [activityStats] unchanged (fed a flat per-area
 * session list rather than a per-source one); Goal Progress reuses DEV-021's own
 * `GoalCountsByStatus`. Neither needs a formula here.
 */
data class LifeAreaAttention(
    val attentionMinutes: Double?,
    val sessionCount: Int,
    val attentionTrendPercent: Double?,
)

/**
 * [currentDurationMinutes]/[previousDurationMinutes] are each one entry per qualifying Session
 * that recorded a `duration_minutes`-keyed [com.stepwise.core.model.SessionMetricValue] — a
 * Session with no such reading contributes to [currentSessionCount] but not to this list, so an
 * empty list and a zero-summing list are never confused (`null` vs. a real `0.0`, the same
 * distinction every other formula in this engine already makes).
 */
fun lifeAreaAttention(
    currentDurationMinutes: List<Double>,
    currentSessionCount: Int,
    previousDurationMinutes: List<Double>,
): LifeAreaAttention {
    val currentTotal = if (currentDurationMinutes.isEmpty()) null else currentDurationMinutes.sum()
    val previousTotal = if (previousDurationMinutes.isEmpty()) null else previousDurationMinutes.sum()
    val trendPercent =
        if (currentTotal == null || previousTotal == null || previousTotal == 0.0) {
            null
        } else {
            (currentTotal - previousTotal) / previousTotal * HUNDRED_PERCENT
        }
    return LifeAreaAttention(
        attentionMinutes = currentTotal,
        sessionCount = currentSessionCount,
        attentionTrendPercent = trendPercent,
    )
}

private const val HUNDRED_PERCENT = 100.0
