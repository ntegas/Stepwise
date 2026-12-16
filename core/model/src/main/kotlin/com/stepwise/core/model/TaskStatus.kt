package com.stepwise.core.model

import kotlinx.datetime.LocalDate

/**
 * Always DERIVED from a Task's `Session`/`ExecutionStatus` plus its checklist state via
 * [com.stepwise.domain.usecase.statusFrom] - never stored or set independently. Sits alongside,
 * not instead of, the two status axes `/ARCHITECTURE.md` §6 says must never be conflated
 * ([LifecycleStatus], [ExecutionStatus]); this is a read-only projection of the second one for a
 * one-off Task's checklist, not a third independent source of truth.
 */
enum class TaskStatus {
    NOT_DONE,
    PARTIAL,
    DONE,
}

data class TaskWithStatus(
    val task: Task,
    val status: TaskStatus,
    val recordedDate: LocalDate? = null,
    val recordedStatus: ExecutionStatus? = null,
)
