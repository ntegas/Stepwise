package com.stepwise.feature.tasksinbox

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.res.stringResource
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.stepwise.core.common.AppResult
import com.stepwise.core.common.Clock
import com.stepwise.core.designsystem.component.StepwiseCheckCircle
import com.stepwise.core.designsystem.component.StepwiseCheckState
import com.stepwise.core.designsystem.component.StepwiseDialog
import com.stepwise.core.model.TaskId
import com.stepwise.core.model.TaskStatus
import com.stepwise.core.model.TaskWithStatus
import com.stepwise.domain.repository.AuthRepository
import com.stepwise.domain.usecase.CycleAgendaMarkUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.datetime.TimeZone
import javax.inject.Inject
import com.stepwise.core.designsystem.R as DesignSystemR

/** Shared by Inbox and list detail. A checklist can only be changed through its own steps. */
@Composable
internal fun TaskRowMark(
    row: TaskWithStatus,
    open: () -> Unit,
    model: TaskRowMarkViewModel = hiltViewModel(),
) {
    val pending by model.pending.collectAsStateWithLifecycle()
    val failure by model.failure.collectAsStateWithLifecycle()
    val (check, label) =
        when (row.status) {
            TaskStatus.DONE -> StepwiseCheckState.DONE to DesignSystemR.string.action_status_done
            TaskStatus.PARTIAL -> StepwiseCheckState.PARTIAL to DesignSystemR.string.action_status_partial
            TaskStatus.NOT_DONE -> StepwiseCheckState.IDLE to DesignSystemR.string.action_status_not_done
        }
    StepwiseCheckCircle(
        state = check,
        onClick = { if (row.task.steps.isEmpty()) model.mark(row) else open() },
        contentDescription = stringResource(label),
        enabled = row.task.id !in pending,
    )
    if (failure == row.task.id) {
        StepwiseDialog(
            title = stringResource(R.string.task_mark_unavailable),
            confirmLabel = stringResource(R.string.task_open_action),
            onConfirm = {
                model.dismiss()
                open()
            },
            onDismiss = model::dismiss,
            dismissLabel = stringResource(R.string.inbox_cancel_action),
        )
    }
}

@HiltViewModel
internal class TaskRowMarkViewModel
    @Inject
    constructor(
        private val auth: AuthRepository,
        private val cycle: CycleAgendaMarkUseCase,
        private val clock: Clock,
    ) : ViewModel() {
        private val busy = MutableStateFlow<Set<TaskId>>(emptySet())
        private val failed = MutableStateFlow<TaskId?>(null)
        val pending = busy.asStateFlow()
        val failure = failed.asStateFlow()

        fun mark(row: TaskWithStatus) {
            val id = row.task.id
            if (id in busy.value) return
            busy.value += id
            viewModelScope.launch {
                try {
                    val owner = auth.observeUserId().first()
                    if (owner == row.task.userId) {
                        val today = clock.todayIn(TimeZone.currentSystemDefault())
                        if (cycle.execute(owner, row, today) is AppResult.Failure) failed.value = id
                    }
                } finally {
                    busy.value -= id
                }
            }
        }

        fun dismiss() {
            failed.value = null
        }
    }
