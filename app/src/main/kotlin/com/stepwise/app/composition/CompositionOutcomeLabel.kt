package com.stepwise.app.composition

import com.stepwise.app.R
import com.stepwise.domain.usecase.CompositionOutcome

/**
 * Shared with [com.stepwise.app.routine.RoutineAgendaScreens] (its own former private copy) and
 * [CompositionHistoryScreen] - the same three-bucket Done/Partial/Not done label a single day's
 * row already shows on Today/Plan, reused rather than redefined a third time.
 */
internal fun CompositionOutcome.label(): Int =
    when (this) {
        CompositionOutcome.DONE -> R.string.routine_done
        CompositionOutcome.PARTIAL -> R.string.routine_partial
        else -> R.string.routine_not_done
    }
