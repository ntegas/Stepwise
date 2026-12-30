package com.stepwise.domain.engine

import com.stepwise.domain.model.Mark
import com.stepwise.domain.model.MarkState
import com.stepwise.domain.model.Review
import kotlinx.datetime.LocalDate

/** The lines of a list shown in parts: which wait for their turn and which come back once to be remembered. */
internal class Queue(
    private val today: LocalDate,
) {
    /** A forgotten line returns to the queue from the next day. */
    fun isWaiting(mark: Mark?): Boolean =
        when {
            mark == null || mark.state == MarkState.PARTIAL -> true
            mark.review == Review.FORGOTTEN -> mark.reviewedOn != today
            else -> mark.learned() == today
        }

    fun state(mark: Mark?): MarkState? =
        when {
            mark == null || mark.review == Review.FORGOTTEN -> null
            mark.state == MarkState.DONE || mark.day == today -> mark.state
            else -> null
        }

    fun comesBack(
        mark: Mark?,
        after: Int,
    ): Boolean =
        mark != null &&
            mark.state == MarkState.DONE &&
            (mark.reviewedOn == today || mark.review == null && mark.learned().plusDays(after) <= today)

    fun reviewState(mark: Mark?): MarkState? = MarkState.DONE.takeIf { mark?.review == Review.REMEMBERED }
}

private fun Mark.learned(): LocalDate = learnedOn ?: day
