package com.stepwise.feature.today

import com.stepwise.core.model.ExecutionStatus
import com.stepwise.domain.usecase.CompletionTarget
import com.stepwise.domain.usecase.toCompletionTarget

data class TodayRoutineProgress(
    val done: Int = 0,
    val total: Int = 0,
)

/** The header counts displayed commitments. An action shown inside a routine is counted once there. */
internal fun TodayUiState.withRoutineProgress(
    routineTargets: Set<CompletionTarget>,
    routines: TodayRoutineProgress,
): TodayUiState {
    if (this !is TodayUiState.Content || (routineTargets.isEmpty() && routines.total == 0)) return this
    val standalone = agenda.items.filterNot { it.toCompletionTarget() in routineTargets }
    return copy(
        agenda =
            agenda.copy(
                completedCount = standalone.count { it.recordedStatus == ExecutionStatus.DONE } + routines.done,
                totalCount = standalone.size + routines.total,
            ),
    )
}
