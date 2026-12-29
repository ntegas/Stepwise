package com.stepwise.app.routine

internal data class RoutineRowLinks(
    val edit: (String) -> Unit,
    val history: (String) -> Unit,
    val activityDetail: (String) -> Unit,
    val timedActivityDetail: (String) -> Unit,
)
