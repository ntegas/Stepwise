package com.stepwise.feature.tasksinbox

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.stepwise.core.common.AppResult
import com.stepwise.core.model.GoalId
import com.stepwise.core.model.ProjectId
import com.stepwise.core.model.Task
import com.stepwise.core.model.TaskId
import com.stepwise.core.model.UserId
import com.stepwise.domain.repository.AuthRepository
import com.stepwise.domain.usecase.CreateTaskCommand
import com.stepwise.domain.usecase.CreateTaskUseCase
import com.stepwise.domain.usecase.EditTaskCommand
import com.stepwise.domain.usecase.EditTaskUseCase
import com.stepwise.domain.usecase.GetGoalsUseCase
import com.stepwise.domain.usecase.GetProjectsUseCase
import com.stepwise.domain.usecase.GetTaskByIdUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import javax.inject.Inject

private const val KEY_TASK_ID = "taskId"

/**
 * Create/Edit Task form (`/ROADMAP.md` DEV-025) — the same shape
 * [ProjectFormViewModel][com.stepwise.feature.goals.ProjectFormViewModel] already established,
 * reused for both Quick Add's "just a title" capture (`/PRODUCT_CANON.md` §17: "Capture now.
 * Organize later.") and Inbox's own full edit affordance ("позже можно добавить дату, связать
 * с Goal/Project, задать priority") — one form, not two, since Quick Add's own entry point never
 * bypasses this screen's validation (it navigates straight into it with every field blank).
 *
 * **Goal/Project "None" actually clears the attachment on save** (`EditTaskCommand.clearGoal`/
 * `clearProject`, DEV-025 review panel, HIGH) — unlike
 * [GoalFormViewModel][com.stepwise.feature.goals.GoalFormViewModel]'s own Life Area/Project
 * picker, which shares the identical "None" chip over the identical null-means-unchanged
 * `EditGoalCommand` convention and does **not** yet clear on save (tracked, disclosed, not
 * fixed here - out of this task's scope; see `PROJECT_STATE.md`'s VERIFICATION DEBT).
 * [priority] has no such escape hatch - it's a free-text number field with no "None" chip, so a
 * blank priority on save means "leave unchanged," not "clear," the same convention
 * `GoalFormViewModel`'s own priority field already carries.
 */
@Suppress("TooManyFunctions") // One on*Changed handler per form field, plus load/save - the form's genuine surface.
@HiltViewModel
class TaskFormViewModel
    @Inject
    @Suppress("LongParameterList") // One repository/Use Case per thing this form loads, picks from, or saves to.
    constructor(
        savedStateHandle: SavedStateHandle,
        private val authRepository: AuthRepository,
        private val getGoalsUseCase: GetGoalsUseCase,
        private val getProjectsUseCase: GetProjectsUseCase,
        private val getTaskByIdUseCase: GetTaskByIdUseCase,
        private val createTaskUseCase: CreateTaskUseCase,
        private val editTaskUseCase: EditTaskUseCase,
    ) : ViewModel() {
        private val editingTaskId: TaskId? = savedStateHandle.get<String>(KEY_TASK_ID)?.let { TaskId(it) }

        private val _state =
            MutableStateFlow(
                TaskFormUiState(mode = editingTaskId?.let { TaskFormMode.Edit(it) } ?: TaskFormMode.Create),
            )
        val state: StateFlow<TaskFormUiState> = _state.asStateFlow()

        init {
            viewModelScope.launch {
                val userId = authRepository.observeUserId().first() ?: return@launch
                loadPickerOptions(userId)
                editingTaskId?.let { loadExistingTask(it, userId) }
            }
        }

        private suspend fun loadPickerOptions(userId: UserId) {
            val goals = (getGoalsUseCase.execute(userId).first() as? AppResult.Success)?.value.orEmpty()
            val projects = (getProjectsUseCase.execute(userId).first() as? AppResult.Success)?.value.orEmpty()
            _state.value = _state.value.copy(goals = goals, projects = projects)
        }

        // Ownership is verified centrally by GetTaskByIdUseCase (via TaskAccess), not re-checked
        // here - a Task that doesn't exist and one that belongs to a different user both come
        // back as the same Failure, so the form simply stays blank for both.
        private suspend fun loadExistingTask(
            taskId: TaskId,
            userId: UserId,
        ) {
            when (val result = getTaskByIdUseCase.execute(userId, taskId)) {
                is AppResult.Success -> _state.value = _state.value.copyFrom(result.value)
                is AppResult.Failure -> _state.value = _state.value.copy(hasError = true)
            }
        }

        fun onTitleChanged(value: String) {
            _state.value = _state.value.copy(title = value, titleError = false, hasError = false)
        }

        fun onDateChanged(value: String) {
            _state.value = _state.value.copy(date = value, dateError = false, hasError = false)
        }

        fun onGoalSelected(id: GoalId?) {
            _state.value = _state.value.copy(goalId = id)
        }

        fun onProjectSelected(id: ProjectId?) {
            _state.value = _state.value.copy(projectId = id)
        }

        fun onPriorityChanged(value: String) {
            _state.value = _state.value.copy(priority = value, priorityError = false, hasError = false)
        }

        fun onArchivedChanged(value: Boolean) {
            _state.value = _state.value.copy(archived = value, hasError = false)
        }

        fun save() {
            val current = _state.value
            if (current.isSubmitting) return
            val result = validateTaskForm(current)
            val validated = result.validated
            if (validated == null) {
                _state.value =
                    current.copy(
                        titleError = result.titleError,
                        dateError = result.dateError,
                        priorityError = result.priorityError,
                    )
                return
            }
            _state.value = current.copy(isSubmitting = true, hasError = false)
            viewModelScope.launch {
                val userId = authRepository.observeUserId().first()
                if (userId == null) {
                    _state.value = _state.value.copy(isSubmitting = false, hasError = true)
                    return@launch
                }
                val saveResult = saveTask(current.mode, validated, current, userId)
                _state.value =
                    when (saveResult) {
                        is AppResult.Success -> _state.value.copy(isSubmitting = false, saved = true)
                        is AppResult.Failure -> _state.value.copy(isSubmitting = false, hasError = true)
                    }
            }
        }

        private suspend fun saveTask(
            mode: TaskFormMode,
            validated: ValidatedTaskFormInput,
            current: TaskFormUiState,
            userId: UserId,
        ): AppResult<Task> =
            when (mode) {
                is TaskFormMode.Create ->
                    createTaskUseCase.execute(
                        CreateTaskCommand(
                            userId = userId,
                            title = validated.title,
                            goalId = current.goalId,
                            projectId = current.projectId,
                            date = validated.date,
                            priority = validated.priority,
                        ),
                    )
                is TaskFormMode.Edit ->
                    editTaskUseCase.execute(
                        EditTaskCommand(
                            userId = userId,
                            taskId = mode.taskId,
                            title = validated.title,
                            goalId = current.goalId,
                            clearGoal = current.goalId == null,
                            projectId = current.projectId,
                            clearProject = current.projectId == null,
                            date = validated.date,
                            clearDate = validated.date == null,
                            priority = validated.priority,
                            archived = current.archived,
                        ),
                    )
            }
    }
