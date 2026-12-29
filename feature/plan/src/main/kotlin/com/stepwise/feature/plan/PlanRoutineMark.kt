package com.stepwise.feature.plan

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import com.stepwise.core.designsystem.theme.StepwiseSpacing
import com.stepwise.core.designsystem.theme.StepwiseStatusColors
import com.stepwise.domain.usecase.CompositionOutcome

private val ROUTINE_MARK_BORDER_WIDTH = 1.dp
private const val ROUTINE_MARK_CORNER_DIVISOR = 4

/**
 * One date's routine summary for the calendar grid/strip. [outcome] is the shared
 * [CompositionOutcome] when every scheduled routine on that date agrees; null means the
 * routines disagree (one done, one missed, ...) - the owner's decision was not to collapse
 * that into an invented "Partial" for the date, so a distinct "mixed" mark is shown instead,
 * disambiguated for TalkBack by [descriptionRes] rather than by shape alone. A date with no
 * *scheduled* routine that day (every row's `children` empty, i.e. a rest day under the
 * schedule) never has an entry at all - callers look it up with `routineMarks[date]` and treat
 * a missing key as "no mark," not [CompositionOutcome.EMPTY].
 */
data class RoutineDayMark(
    val count: Int,
    val outcome: CompositionOutcome?,
)

internal fun calendarDayDescription(
    dateLabel: String,
    routineMarkLabel: String?,
): String = if (routineMarkLabel == null) dateLabel else "$dateLabel. $routineMarkLabel"

/**
 * Shape (not color alone) distinguishes the four single-outcome states, same reasoning as
 * `DensityDots` relying only on color would fail for colorblind users: filled circle (done),
 * filled square (partial), outline circle (planned), outline square (missed). A "mixed" date
 * (several routines, different outcomes - [RoutineDayMark.outcome] null) reuses the filled-circle
 * shape in a distinct tertiary color; TalkBack's [descriptionRes] text, not the shape, is what
 * disambiguates it from "done" (the owner's decision was explicitly not to invent a shared
 * status for a mixed date, so no fifth shape was added for a case meant to read as "see the
 * list," not as its own at-a-glance state).
 */
@Composable
internal fun RoutineMarkDot(
    mark: RoutineDayMark,
    emphasizedColor: Color?,
) {
    val filled = mark.outcome == CompositionOutcome.DONE || mark.outcome == CompositionOutcome.PARTIAL
    val square = mark.outcome == CompositionOutcome.PARTIAL || mark.outcome == CompositionOutcome.MISSED
    val cornerRadius = StepwiseSpacing.extraSmall / ROUTINE_MARK_CORNER_DIVISOR
    val shape = if (square) RoundedCornerShape(cornerRadius) else CircleShape
    val color = emphasizedColor ?: mark.color(MaterialTheme.colorScheme.outline)
    Box(
        modifier =
            Modifier
                .size(StepwiseSpacing.extraSmall)
                .then(
                    if (filled) {
                        Modifier.background(color, shape)
                    } else {
                        Modifier.border(ROUTINE_MARK_BORDER_WIDTH, color, shape)
                    },
                ).clearAndSetSemantics { },
    )
}

internal fun RoutineDayMark.color(neutral: Color): Color =
    when (outcome) {
        CompositionOutcome.DONE -> StepwiseStatusColors.success
        CompositionOutcome.PARTIAL -> StepwiseStatusColors.partial
        CompositionOutcome.MISSED -> StepwiseStatusColors.danger
        CompositionOutcome.PENDING, CompositionOutcome.EMPTY -> neutral
        null -> StepwiseStatusColors.partial
    }

internal fun RoutineDayMark.descriptionRes(): Int =
    when (outcome) {
        CompositionOutcome.DONE -> R.string.plan_routine_mark_done
        CompositionOutcome.PARTIAL -> R.string.plan_routine_mark_partial
        CompositionOutcome.MISSED -> R.string.plan_routine_mark_missed
        CompositionOutcome.PENDING, CompositionOutcome.EMPTY -> R.string.plan_routine_mark_pending
        null -> R.string.plan_routine_mark_mixed
    }
