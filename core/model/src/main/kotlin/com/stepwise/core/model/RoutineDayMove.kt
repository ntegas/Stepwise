package com.stepwise.core.model

import kotlinx.datetime.LocalDate

/** A change to one scheduled routine day, with the steps as they were when it was moved. */
data class RoutineDayMove(
    val routineId: String,
    val from: LocalDate,
    val to: LocalDate,
    val title: String,
    val steps: List<CompositionPlacement>,
)

data class RoutineDayAdjustment(
    val outgoing: RoutineDayMove?,
    val archivedOnDate: Boolean = false,
    val incoming: RoutineDayMove?,
)
