package com.stepwise.feature.search

import com.stepwise.core.model.ActivityId
import com.stepwise.core.model.GoalId
import com.stepwise.core.model.HabitId
import com.stepwise.core.model.ProjectId
import com.stepwise.core.model.TaskId
import kotlinx.datetime.LocalDate

/**
 * One typed-id-per-entity-type result, the same shape [TaskFormMode.Edit] uses rather than a
 * stringly-typed "entity type" enum plus a raw id string — [SearchRoute]'s own `when` dispatches
 * each case to that entity's existing Detail/Edit route, no new ones.
 *
 * **Disclosed scope gap (`/PRODUCT_CANON.md` §56 names Session/History here too)**: Session has
 * no title field to substring-match against (it's a date + metric values, concept §16), so it is
 * left out of this v1 — the same "no clear title field" reasoning this module's own
 * `SearchViewModel` KDoc states for why Session search needs its own design, not a sixth case
 * bolted onto this one.
 */
sealed interface SearchResult {
    val title: String

    data class GoalResult(
        val id: GoalId,
        override val title: String,
        val deadline: LocalDate? = null,
    ) : SearchResult

    data class ActivityResult(
        val id: ActivityId,
        override val title: String,
    ) : SearchResult

    data class HabitResult(
        val id: HabitId,
        override val title: String,
    ) : SearchResult

    data class ProjectResult(
        val id: ProjectId,
        override val title: String,
        val namedList: Boolean = false,
    ) : SearchResult

    data class TaskResult(
        val id: TaskId,
        override val title: String,
        val date: LocalDate? = null,
        val listTitle: String? = null,
    ) : SearchResult
}
