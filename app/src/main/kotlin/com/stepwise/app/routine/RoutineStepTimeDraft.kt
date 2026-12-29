package com.stepwise.app.routine

import com.stepwise.core.model.CompositionPlacement
import com.stepwise.core.model.RoutineTimeTracking

internal data class RoutineStepTimeDraft(
    val mode: RoutineTimeTracking = RoutineTimeTracking.NONE,
    val minutes: String = "",
) {
    val plannedMinutes: Int?
        get() = minutes.toIntOrNull()?.takeIf { it > 0 && mode == RoutineTimeTracking.PLANNED }

    val invalid: Boolean
        get() = mode == RoutineTimeTracking.PLANNED && plannedMinutes == null
}

internal fun CompositionPlacement.withTimeTracking(draft: RoutineStepTimeDraft): CompositionPlacement =
    copy(timeTracking = draft.mode, plannedMinutes = draft.plannedMinutes)
