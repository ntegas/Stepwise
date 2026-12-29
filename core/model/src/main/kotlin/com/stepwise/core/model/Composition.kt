package com.stepwise.core.model

import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime

data class Composition(
    val id: String,
    val kind: CompositionKind,
    val revisions: List<CompositionRevision>,
    val archived: Boolean = false,
    val archivePeriods: List<RoutineArchivePeriod> = emptyList(),
    // NAVIGATION_FIX_PROMPTS.md Block 2 / ADR-023: a display-only shortcut set once at creation
    // (never re-set on a later edit) - the Goal/List card shows this routine is linked, but real
    // progress contribution stays exactly where it already was: the child Activities'/Tasks' own
    // goal_activity_links. Never read this field to compute progress.
    val goalId: GoalId? = null,
    val projectId: ProjectId? = null,
)

data class CompositionRevision(
    val effectiveOn: LocalDate,
    val title: String,
    val placements: List<CompositionPlacement>,
)

data class CompositionRevisionAtDate(
    val compositionId: String,
    val kind: CompositionKind,
    val revision: CompositionRevision,
)

/** Optional time recording for a scheduled routine step. */
enum class RoutineTimeTracking {
    NONE,
    ACTUAL,
    PLANNED,
}

data class CompositionPlacement(
    val id: String,
    val sourceType: ExecutableKind,
    val sourceId: String,
    val ruleId: RecurrenceRuleId?,
    val pattern: RecurrencePattern?,
    val startsOn: LocalDate?,
    val endsOn: LocalDate?,
    val time: LocalTime?,
    val timeTracking: RoutineTimeTracking = RoutineTimeTracking.NONE,
    val plannedMinutes: Int? = null,
)

data class RoutineArchivePeriod(
    val from: LocalDate,
    val resumedOn: LocalDate?,
)
