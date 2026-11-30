package com.stepwise.feature.vision

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.stepwise.core.common.AppResult
import com.stepwise.core.model.LifeArea
import com.stepwise.core.model.LifeAreaId
import com.stepwise.core.model.UserId
import com.stepwise.domain.repository.AuthRepository
import com.stepwise.domain.usecase.CreateLifeAreaCommand
import com.stepwise.domain.usecase.CreateLifeAreaUseCase
import com.stepwise.domain.usecase.EditLifeAreaCommand
import com.stepwise.domain.usecase.EditLifeAreaUseCase
import com.stepwise.domain.usecase.GetLifeAreaByIdUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import javax.inject.Inject

private const val KEY_LIFE_AREA_ID = "lifeAreaId"

/**
 * Create/Edit Life Area form (`/ROADMAP.md` DEV-021) — the same shape
 * [com.stepwise.feature.goals.GoalFormViewModel] already established for Create/Edit.
 * [com.stepwise.domain.usecase.LifeAreaValidation]'s non-blank-name rule is re-checked here too
 * (not just left to the Use Case layer) so the field gets an inline error instead of a generic
 * save failure — the same reasoning [GoalFormValidation][com.stepwise.feature.goals.GoalFormValidation]
 * documents for Goal's own title field.
 */
@HiltViewModel
class LifeAreaFormViewModel
    @Inject
    constructor(
        savedStateHandle: SavedStateHandle,
        private val authRepository: AuthRepository,
        private val getLifeAreaByIdUseCase: GetLifeAreaByIdUseCase,
        private val createLifeAreaUseCase: CreateLifeAreaUseCase,
        private val editLifeAreaUseCase: EditLifeAreaUseCase,
    ) : ViewModel() {
        private val editingLifeAreaId: LifeAreaId? =
            savedStateHandle.get<String>(KEY_LIFE_AREA_ID)?.let { LifeAreaId(it) }

        private val _state =
            MutableStateFlow(
                LifeAreaFormUiState(
                    mode = editingLifeAreaId?.let { LifeAreaFormMode.Edit(it) } ?: LifeAreaFormMode.Create,
                ),
            )
        val state: StateFlow<LifeAreaFormUiState> = _state.asStateFlow()

        init {
            editingLifeAreaId?.let { lifeAreaId ->
                viewModelScope.launch {
                    val userId = authRepository.observeUserId().first() ?: return@launch
                    when (val result = getLifeAreaByIdUseCase.execute(userId, lifeAreaId)) {
                        is AppResult.Success -> _state.value = _state.value.copyFrom(result.value)
                        is AppResult.Failure -> _state.value = _state.value.copy(hasError = true)
                    }
                }
            }
        }

        fun onNameChanged(value: String) {
            _state.value = _state.value.copy(name = value, nameError = false, hasError = false)
        }

        fun onIconChanged(value: String) {
            _state.value = _state.value.copy(icon = value, hasError = false)
        }

        fun onCategoryChanged(value: String) {
            _state.value = _state.value.copy(category = value, hasError = false)
        }

        fun onArchivedChanged(value: Boolean) {
            _state.value = _state.value.copy(archived = value, hasError = false)
        }

        fun save() {
            val current = _state.value
            if (current.isSubmitting) return
            val name = current.name.trim()
            if (name.isBlank()) {
                _state.value = current.copy(nameError = true)
                return
            }
            _state.value = current.copy(isSubmitting = true, hasError = false, nameError = false)
            viewModelScope.launch {
                val userId = authRepository.observeUserId().first()
                if (userId == null) {
                    _state.value = _state.value.copy(isSubmitting = false, hasError = true)
                    return@launch
                }
                val saveResult = saveLifeArea(current.mode, name, current, userId)
                _state.value =
                    when (saveResult) {
                        is AppResult.Success -> _state.value.copy(isSubmitting = false, saved = true)
                        is AppResult.Failure -> _state.value.copy(isSubmitting = false, hasError = true)
                    }
            }
        }

        private suspend fun saveLifeArea(
            mode: LifeAreaFormMode,
            name: String,
            current: LifeAreaFormUiState,
            userId: UserId,
        ): AppResult<LifeArea> =
            when (mode) {
                is LifeAreaFormMode.Create ->
                    createLifeAreaUseCase.execute(
                        CreateLifeAreaCommand(
                            userId = userId,
                            name = name,
                            icon = current.icon.trim().ifBlank { null },
                            category = current.category.trim().ifBlank { null },
                        ),
                    )
                is LifeAreaFormMode.Edit ->
                    editLifeAreaUseCase.execute(
                        EditLifeAreaCommand(
                            userId = userId,
                            lifeAreaId = mode.lifeAreaId,
                            name = name,
                            icon = current.icon.trim().ifBlank { null },
                            category = current.category.trim().ifBlank { null },
                            archived = current.archived,
                        ),
                    )
            }
    }
