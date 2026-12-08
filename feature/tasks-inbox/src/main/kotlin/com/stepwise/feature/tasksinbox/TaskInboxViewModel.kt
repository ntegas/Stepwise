package com.stepwise.feature.tasksinbox

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.stepwise.core.common.AppResult
import com.stepwise.core.model.TaskId
import com.stepwise.core.model.TaskWithStatus
import com.stepwise.domain.repository.AuthRepository
import com.stepwise.domain.usecase.DeleteTaskUseCase
import com.stepwise.domain.usecase.EditTaskCommand
import com.stepwise.domain.usecase.EditTaskUseCase
import com.stepwise.domain.usecase.GetTaskInboxUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Inbox/Unscheduled (`/ROADMAP.md` DEV-025, `/PRODUCT_CANON.md` §17: "Capture now. Organize
 * later.") — reactively driven by [GetTaskInboxUseCase], the same reactivity
 * [ProjectListViewModel][com.stepwise.feature.goals.ProjectListViewModel] already established.
 * "Archive" is a one-tap row action straight through [EditTaskUseCase] (no confirm dialog - a
 * Task can be unarchived again from [TaskFormScreen], so this isn't destructive the way delete
 * is); "Delete" asks first, the same shape Milestone delete already established.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class TaskInboxViewModel
    @Inject
    constructor(
        private val authRepository: AuthRepository,
        private val getTaskInboxUseCase: GetTaskInboxUseCase,
        private val editTaskUseCase: EditTaskUseCase,
        private val deleteTaskUseCase: DeleteTaskUseCase,
    ) : ViewModel() {
        private val _state = MutableStateFlow<TaskInboxUiState>(TaskInboxUiState.Loading)
        val state: StateFlow<TaskInboxUiState> = _state.asStateFlow()

        init {
            viewModelScope.launch {
                authRepository
                    .observeUserId()
                    .flatMapLatest { userId ->
                        if (userId == null) {
                            flowOf<AppResult<List<TaskWithStatus>>?>(null)
                        } else {
                            getTaskInboxUseCase.execute(userId)
                        }
                    }.collect { result -> _state.value = result.toUiState() }
            }
        }

        private fun AppResult<List<TaskWithStatus>>?.toUiState(): TaskInboxUiState =
            when (this) {
                null -> TaskInboxUiState.SignedOut
                is AppResult.Success -> TaskInboxUiState.Content(tasks = value.sortedByDescending { it.task.createdAt })
                is AppResult.Failure -> TaskInboxUiState.Error
            }

        fun onArchiveClicked(taskId: TaskId) {
            viewModelScope.launch {
                val userId = authRepository.observeUserId().first() ?: return@launch
                val result = editTaskUseCase.execute(EditTaskCommand(userId = userId, taskId = taskId, archived = true))
                if (result is AppResult.Failure) updateContent { it.copy(actionError = true) }
            }
        }

        fun onDeleteClicked(taskId: TaskId) {
            updateContent { it.copy(taskPendingDeleteId = taskId, actionError = false) }
        }

        fun onDeleteDismissed() {
            updateContent { it.copy(taskPendingDeleteId = null) }
        }

        fun onDeleteConfirmed() {
            val content = _state.value as? TaskInboxUiState.Content ?: return
            val taskId = content.taskPendingDeleteId ?: return
            viewModelScope.launch {
                val userId = authRepository.observeUserId().first()
                if (userId == null) {
                    updateContent { it.copy(taskPendingDeleteId = null, actionError = true) }
                    return@launch
                }
                when (deleteTaskUseCase.execute(userId, taskId)) {
                    is AppResult.Success -> updateContent { it.copy(taskPendingDeleteId = null) }
                    is AppResult.Failure -> updateContent { it.copy(taskPendingDeleteId = null, actionError = true) }
                }
            }
        }

        private fun updateContent(transform: (TaskInboxUiState.Content) -> TaskInboxUiState.Content) {
            val current = _state.value
            if (current is TaskInboxUiState.Content) {
                _state.value = transform(current)
            }
        }
    }
