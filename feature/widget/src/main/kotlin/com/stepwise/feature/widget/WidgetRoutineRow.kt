package com.stepwise.feature.widget

import com.stepwise.core.model.ExecutionStatus
import com.stepwise.core.model.TodayItem
import com.stepwise.domain.usecase.CompletionTarget
import com.stepwise.domain.usecase.RoutineDay
import com.stepwise.domain.usecase.toCompletionTarget

/**
 * One of today's scheduled routines (plan §3) - the Widget's own, narrower projection of
 * [RoutineDay], resolved to titles once (mirroring `:app`'s own `RoutineAgendaViewModel.readTitles`
 * shape, independently, since `:feature:widget` cannot depend on `:app`).
 */
internal data class WidgetRoutineRow(
    val compositionId: String,
    val title: String,
    val doneCount: Int,
    val totalCount: Int,
    val stepTitles: List<String>,
)

/**
 * Every [CompletionTarget] today's routines already cover - the same filter
 * `:app`'s own `TodayWithRoutines`/`RoutineAgendaState.targets` applies, independently derived
 * here since the Widget has no access to that `:app`-only state holder. Used by
 * [standaloneTodayItems] so a routine's own step is never shown a second time as if it were a
 * free-standing Today item.
 */
internal fun routineCoveredTargets(days: List<RoutineDay>): Set<CompletionTarget> =
    days.flatMap { day -> day.children.map { it.child.target } }.toSet()

/**
 * [items] with every already-completed row and every routine-covered row removed (plan §3: "a
 * routine step must not show again as a standalone item where it is already accounted for in the
 * routine").
 */
internal fun standaloneTodayItems(
    items: List<TodayItem>,
    routineTargets: Set<CompletionTarget>,
): List<TodayItem> = items.filterNot { it.isCompleted || it.toCompletionTarget() in routineTargets }

/**
 * Only the routines actually scheduled today (a rest day has no children and is never shown as
 * its own row), each resolved to a display-ready [WidgetRoutineRow].
 */
internal fun todayRoutineRows(
    days: List<RoutineDay>,
    titles: Map<CompletionTarget, String>,
): List<WidgetRoutineRow> =
    days.filter { it.children.isNotEmpty() }.map { row ->
        WidgetRoutineRow(
            compositionId = row.day.compositionId,
            title = row.day.title,
            doneCount = row.children.count { it.status == ExecutionStatus.DONE },
            totalCount = row.children.size,
            stepTitles = row.children.mapNotNull { titles[it.child.target] },
        )
    }
