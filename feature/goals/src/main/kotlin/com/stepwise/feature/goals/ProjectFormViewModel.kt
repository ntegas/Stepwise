package com.stepwise.feature.goals

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.stepwise.core.common.AppResult
import com.stepwise.core.model.GoalId
import com.stepwise.core.model.LifeAreaId
import com.stepwise.core.model.Project
import com.stepwise.core.model.ProjectId
import com.stepwise.core.model.UserId
import com.stepwise.domain.repository.AuthRepository
import com.stepwise.domain.usecase.CreateProjectCommand
import com.stepwise.domain.usecase.CreateProjectUseCase
import com.stepwise.domain.usecase.EditProjectCommand
import com.stepwise.domain.usecase.EditProjectUseCase
import com.stepwise.domain.usecase.GetGoalsUseCase
import com.stepwise.domain.usecase.GetLifeAreasUseCase
import com.stepwise.domain.usecase.GetProjectByIdUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import javax.inject.Inject

private const val KEY_PROJECT_ID = "projectId"

/**
 * Create/Edit Project form (`/ROADMAP.md` DEV-023) — the same shape
 * [LifeAreaFormViewModel][com.stepwise.feature.vision.LifeAreaFormViewModel] already established
 * for Create/Edit, plus the optional Goal/Life Area pickers [GoalFormViewModel] already
 * established for its own (reverse-direction) attachment fields.
 */
@Suppress("TooManyFunctions") // One on*Changed handler per form field, plus load/save - the form's genuine surface.
@HiltViewModel
class ProjectFormViewModel
    @Inject
    @Suppress("LongParameterList") // One repository/Use Case per thing this form loads, picks from, or saves to.
    constructor(
        savedStateHandle: SavedStateHandle,
        private val authRepository: AuthRepository,
        private val getGoalsUseCase: GetGoalsUseCase,
        private val getLifeAreasUseCase: GetLifeAreasUseCase,
        private val getProjectByIdUseCase: GetProjectByIdUseCase,
        private val createProjectUseCase: CreateProjectUseCase,
        private val editProjectUseCase: EditProjectUseCase,
    ) : ViewModel() {
        private val editingProjectId: ProjectId? =
            savedStateHandle.get<String>(KEY_PROJECT_ID)?.let { ProjectId(it) }

        private val _state =
            MutableStateFlow(
                ProjectFormUiState(
                    mode = editingProjectId?.let { ProjectFormMode.Edit(it) } ?: ProjectFormMode.Create,
                ),
            )
        val state: StateFlow<ProjectFormUiState> = _state.asStateFlow()

        init {
            viewModelScope.launch {
                val userId = authRepository.observeUserId().first() ?: return@launch
                loadPickerOptions(userId)
                editingProjectId?.let { loadExistingProject(it, userId) }
            }
        }

        private suspend fun loadPickerOptions(userId: UserId) {
            val goals = (getGoalsUseCase.execute(userId).first() as? AppResult.Success)?.value.orEmpty()
            val lifeAreas = (getLifeAreasUseCase.execute(userId).first() as? AppResult.Success)?.value.orEmpty()
            _state.value = _state.value.copy(goals = goals, lifeAreas = lifeAreas)
        }

        // Ownership is verified centrally by GetProjectByIdUseCase (via ProjectAccess), not
        // re-checked here - a Project that doesn't exist and one that belongs to a different
        // user both come back as the same Failure, so the form simply stays blank for both.
        private suspend fun loadExistingProject(
            projectId: ProjectId,
            userId: UserId,
        ) {
            when (val result = getProjectByIdUseCase.execute(userId, projectId)) {
                is AppResult.Success -> _state.value = _state.value.copyFrom(result.value)
                is AppResult.Failure -> _state.value = _state.value.copy(hasError = true)
            }
        }

        fun onTitleChanged(value: String) {
            _state.value = _state.value.copy(title = value, titleError = false, hasError = false)
        }

        fun onGoalSelected(id: GoalId?) {
            _state.value = _state.value.copy(goalId = id)
        }

        fun onLifeAreaSelected(id: LifeAreaId?) {
            _state.value = _state.value.copy(lifeAreaId = id)
        }

        fun onArchivedChanged(value: Boolean) {
            _state.value = _state.value.copy(archived = value, hasError = false)
        }

        fun save() {
            val current = _state.value
            if (current.isSubmitting) return
            val title = current.title.trim()
            if (title.isBlank()) {
                _state.value = current.copy(titleError = true)
                return
            }
            _state.value = current.copy(isSubmitting = true, hasError = false, titleError = false)
            viewModelScope.launch {
                val userId = authRepository.observeUserId().first()
                if (userId == null) {
                    _state.value = _state.value.copy(isSubmitting = false, hasError = true)
                    return@launch
                }
                val saveResult = saveProject(current.mode, title, current, userId)
                _state.value =
                    when (saveResult) {
                        is AppResult.Success -> _state.value.copy(isSubmitting = false, saved = true)
                        is AppResult.Failure -> _state.value.copy(isSubmitting = false, hasError = true)
                    }
            }
        }

        private suspend fun saveProject(
            mode: ProjectFormMode,
            title: String,
            current: ProjectFormUiState,
            userId: UserId,
        ): AppResult<Project> =
            when (mode) {
                is ProjectFormMode.Create ->
                    createProjectUseCase.execute(
                        CreateProjectCommand(
                            userId = userId,
                            title = title,
                            goalId = current.goalId,
                            lifeAreaId = current.lifeAreaId,
                        ),
                    )
                is ProjectFormMode.Edit ->
                    editProjectUseCase.execute(
                        EditProjectCommand(
                            userId = userId,
                            projectId = mode.projectId,
                            title = title,
                            goalId = current.goalId,
                            lifeAreaId = current.lifeAreaId,
                            archived = current.archived,
                        ),
                    )
            }
    }
