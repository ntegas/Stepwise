package com.stepwise.app.routine

internal data class RoutineRowLinks(
    val edit: (String) -> Unit,
    val history: (String) -> Unit,
)
