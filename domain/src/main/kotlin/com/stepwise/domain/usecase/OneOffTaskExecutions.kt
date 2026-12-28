package com.stepwise.domain.usecase

import com.stepwise.core.model.ExecutableKind
import com.stepwise.core.model.ExecutionStatus
import com.stepwise.core.model.Session
import com.stepwise.core.model.SessionId
import com.stepwise.core.model.SessionIdentity
import com.stepwise.core.model.Task
import com.stepwise.core.model.TaskStatus

internal class OneOffTaskExecutions(
    private val sessionsById: Map<SessionId, Session>,
) {
    private val latestResults =
        sessionsById.values
            .filter { it.isRecordedOneOffTaskResult() }
            .groupBy { it.userId to it.sourceId }
            .mapValues { (_, sessions) -> sessions.maxBy(Session::date) }

    fun forTask(task: Task): Session? {
        val date = task.checklistCompletedOn ?: task.date
        val executionId = date?.let { SessionIdentity.deterministicId(ExecutableKind.TASK, task.id.value, it) }
        val exact =
            executionId?.let(sessionsById::get)?.takeIf {
                it.userId == task.userId &&
                    it.sourceType == ExecutableKind.TASK &&
                    it.sourceId == task.id.value &&
                    !it.sync.isDeleted &&
                    it.status != ExecutionStatus.RESCHEDULED
            }
        return exact ?: if (task.steps.isEmpty() && task.checklistCompletedOn == null) {
            latestResults[task.userId to task.id.value]
        } else {
            null
        }
    }

    private fun Session.isRecordedOneOffTaskResult(): Boolean =
        sourceType == ExecutableKind.TASK &&
            !sync.isDeleted &&
            (status == ExecutionStatus.DONE || status == ExecutionStatus.PARTIAL) &&
            id == SessionIdentity.deterministicId(ExecutableKind.TASK, sourceId, date)
}

internal fun Task.statusFrom(execution: Session?): TaskStatus =
    when {
        execution?.status == ExecutionStatus.DONE -> TaskStatus.DONE
        execution?.status == ExecutionStatus.PARTIAL -> TaskStatus.PARTIAL
        execution == null && checklistCompletedOn == null && steps.any { it.checked } -> TaskStatus.PARTIAL
        else -> TaskStatus.NOT_DONE
    }
