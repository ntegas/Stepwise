package com.stepwise.feature.progress

import com.stepwise.core.calculation.PeriodKind
import com.stepwise.core.model.ExecutableKind
import com.stepwise.core.model.GoalId
import com.stepwise.core.model.LifeAreaId
import com.stepwise.domain.usecase.LifetimePracticeEntry

/**
 * The four categories this pass of the Progress tab (`/ROADMAP.md` DEV-024, `/PRODUCT_CANON.md`
 * §72) actually covers. §72 names six (Overall, Life Areas, Goals, Activities, Habits, Tasks) -
 * narrowed here the same way DEV-019/DEV-020 each disclosed a narrower-than-the-one-liner scope
 * rather than guess at an invented rollup: [TASKS] is left out because no standalone Task list
 * Use Case or UI exists yet at all (confirmed during DEV-024's own scoping - the same gap
 * DEV-023's closeout already disclosed as open verification debt), and a plain "Overall" number
 * has no existing computed value anywhere in this codebase to call rather than invent - building
 * either here would mean inventing new analytics, the one thing this task's own completion
 * criteria forbids. [GOALS] is first/default, closest to what "Overall" would mean in practice.
 */
enum class ProgressCategory { GOALS, ACTIVITIES, HABITS, LIFE_AREAS }

data class GoalProgressRow(
    val goalId: GoalId,
    val title: String,
    val percent: Double?,
)

data class SourceStatsRow(
    val sourceType: ExecutableKind,
    val sourceId: String,
    val title: String,
    val executionRate: Double?,
    val trend: Double?,
)

data class LifeAreaBalanceRow(
    val lifeAreaId: LifeAreaId,
    val name: String,
    val attentionMinutes: Double?,
    val executionRate: Double?,
    val trendPercent: Double?,
)

/**
 * `:feature:progress`'s own top-level state - the same explicit loading/signed-out/error shape
 * every other `:feature:*` list screen already established. [Content.isLoadingCategory] covers
 * only the category-switch/period-switch reload, not the whole screen, so switching tabs doesn't
 * flash the full-screen [Loading] a second time.
 */
sealed interface ProgressUiState {
    data object Loading : ProgressUiState

    data object SignedOut : ProgressUiState

    data object Error : ProgressUiState

    data class Content(
        val period: PeriodKind = PeriodKind.WEEK,
        val category: ProgressCategory = ProgressCategory.GOALS,
        val goals: List<GoalProgressRow> = emptyList(),
        val activities: List<SourceStatsRow> = emptyList(),
        val habits: List<SourceStatsRow> = emptyList(),
        val lifeAreas: List<LifeAreaBalanceRow> = emptyList(),
        val isLoadingCategory: Boolean = false,
        // ADR-025's "lifetime map" (PRODUCT_CANON.md §79, ARCHITECTURE.md P10/P11) - a secondary,
        // progressively-disclosed section under Activities (Timer is Activity-only), never
        // loaded until the user expands it (ProgressViewModel.onLifetimeHoursToggled). Titles are
        // resolved against [activities] at render time, not baked in here - baking them in at
        // load time raced against activities' own independent load (FB-W10 logic review, MEDIUM).
        val lifetimeHoursExpanded: Boolean = false,
        val isLoadingLifetimeHours: Boolean = false,
        val lifetimeHours: List<LifetimePracticeEntry> = emptyList(),
    ) : ProgressUiState
}
