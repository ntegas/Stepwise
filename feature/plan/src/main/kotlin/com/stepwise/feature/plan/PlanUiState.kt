package com.stepwise.feature.plan

import com.stepwise.core.model.PlanAgenda
import com.stepwise.core.model.TaskId
import com.stepwise.domain.usecase.CompletionTarget
import kotlinx.datetime.LocalDate

/**
 * [Content.today] lets [PlanScreen] highlight the current day without reading platform time
 * itself (`/DEVELOPMENT_PROTOCOL.md` rule 11's "no raw system time API outside Clock" — the
 * ViewModel is the one place that reads [com.stepwise.core.common.Clock], same as
 * `TodayViewModel`'s own `TimeZone.currentSystemDefault()` boundary).
 *
 * A failed reschedule is reported through [PlanEvent.RescheduleFailed] (a one-shot event,
 * `:feature:today`'s own `TodayEvent.CompletionFailed` pattern), not a persisted field here —
 * review found DEV-017's first draft used a persisted `actionFailed: Boolean` that never reset
 * on week navigation, so a failure from one week stayed visible after paging away to an
 * unrelated week (DEV-017 review, user-flow reviewer, HIGH).
 */
sealed interface PlanUiState {
    data object Loading : PlanUiState

    data object SignedOut : PlanUiState

    data object Error : PlanUiState

    data class Content(
        val agenda: PlanAgenda,
        val today: LocalDate,
        val rescheduleTarget: PlanRescheduleTarget? = null,
        val window: PlanWindow = PlanWindow(today),
    ) : PlanUiState {
        val displayedDays
            get() =
                when (window.period) {
                    PlanPeriod.WEEK, PlanPeriod.DAY -> agenda.days
                    PlanPeriod.MONTH -> agenda.days.filter { it.date == window.date }
                    PlanPeriod.YEAR -> emptyList()
                }
    }
}

/** A one-off, non-persisted signal for `PlanScreen` to show (a Snackbar) and then forget. */
sealed interface PlanEvent {
    data object RescheduleFailed : PlanEvent

    /**
     * FIX-10-15 #7 - a failed undo (`PlanItemAction`'s completed-item tap), distinct wording
     * from [RescheduleFailed].
     */
    data object CompletionFailed : PlanEvent
}

/**
 * The one item currently being rescheduled, i.e. the date picker is open for it. [completionTarget]
 * is computed once, from the actual [com.stepwise.core.model.TodayItem] row, at the moment the
 * user taps reschedule ([PlanViewModel.onRescheduleClicked]) via
 * [com.stepwise.domain.usecase.toCompletionTarget] - stored ready-to-use rather than
 * reconstructed from scratch once a date is actually picked.
 *
 * [isRecurring] tells [RescheduleDialog] whether this moves one occurrence of a recurring series
 * (the rest of the series stays on its normal pattern) or a plain one-off Task's own date, so the
 * dialog can say which (DEV-017 review, user-flow reviewer, MEDIUM — the first draft's dialog
 * never distinguished the two, risking a user believing they just moved a whole recurring series).
 * [isRecurring] doubles as the gate for offering [RescheduleScope.THIS_AND_FUTURE] (FIX-10-15 #4,
 * owner-approved 2026-12-15: "extend ADR-024's mechanism" to plain recurring actions) — a recurring
 * checklist item never reaches this state at all ([PlanViewModel.onRescheduleClicked] already
 * refuses to open the dialog for one), so [isRecurring] true here always means [checklistTaskId]
 * is null. A pattern [ShiftFutureOccurrencesUseCase][com.stepwise.domain.usecase.ShiftFutureOccurrencesUseCase]
 * can't shift (Monthly/Custom) is rejected by that use case itself, not pre-filtered here.
 */
data class PlanRescheduleTarget(
    val title: String,
    val completionTarget: CompletionTarget,
    val isRecurring: Boolean,
    val checklistTaskId: TaskId? = null,
)

/**
 * Which occurrences a Plan reschedule applies to — [ONLY_THIS] is the pre-existing single-occurrence
 * move, [THIS_AND_FUTURE] is FIX-10-15 #4's extension of ADR-024's "shift remaining" to plain
 * recurring actions, via [com.stepwise.domain.usecase.ShiftFutureOccurrencesUseCase].
 */
enum class RescheduleScope { ONLY_THIS, THIS_AND_FUTURE }
