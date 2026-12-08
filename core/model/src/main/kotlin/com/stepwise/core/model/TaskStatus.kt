package com.stepwise.core.model

enum class TaskStatus {
    NOT_DONE,
    PARTIAL,
    DONE,
}

data class TaskWithStatus(
    val task: Task,
    val status: TaskStatus,
)
