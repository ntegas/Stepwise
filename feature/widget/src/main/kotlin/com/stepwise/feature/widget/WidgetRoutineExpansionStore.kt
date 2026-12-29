package com.stepwise.feature.widget

import com.stepwise.core.model.UserId
import kotlinx.datetime.LocalDate

/**
 * Whether one routine's card is shown expanded on one Home Screen Widget instance (plan §3,
 * `docs/design/TODAY_COPY_WIDGET_PLAN.md`). Scoped by the same key chain `:app`'s own
 * `LocalTodayOrderStore` already uses - owner, then widget instance, then routine, then date -
 * so two widget instances, or two accounts signed in one after another on the same device, never
 * share this choice.
 */
interface WidgetRoutineExpansionStore {
    fun isExpanded(
        owner: UserId,
        appWidgetId: Int,
        compositionId: String,
        date: LocalDate,
    ): Boolean

    fun setExpanded(
        owner: UserId,
        appWidgetId: Int,
        compositionId: String,
        date: LocalDate,
        expanded: Boolean,
    )
}
