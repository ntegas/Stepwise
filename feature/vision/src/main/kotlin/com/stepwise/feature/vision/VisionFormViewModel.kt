package com.stepwise.feature.vision

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.stepwise.core.common.AppResult
import com.stepwise.core.model.LifeAreaId
import com.stepwise.core.model.UserId
import com.stepwise.domain.repository.AuthRepository
import com.stepwise.domain.usecase.GetLifeAreaByIdUseCase
import com.stepwise.domain.usecase.GetVisionsUseCase
import com.stepwise.domain.usecase.SaveVisionCommand
import com.stepwise.domain.usecase.SaveVisionUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import javax.inject.Inject

private const val KEY_LIFE_AREA_ID = "lifeAreaId"

/**
 * Create/edit a [com.stepwise.core.model.Vision] — whole-life when no Life Area id is passed in,
 * per-area otherwise (`/ROADMAP.md` DEV-021). One form handles both create and edit, the same way
 * [SaveVisionUseCase] does — there is no separate `VisionFormMode`, only whether
 * [VisionFormUiState.existingVisionId] came back populated after [loadExisting].
 */
@HiltViewModel
class VisionFormViewModel
    @Inject
    constructor(
        savedStateHandle: SavedStateHandle,
        private val authRepository: AuthRepository,
        private val getVisionsUseCase: GetVisionsUseCase,
        private val getLifeAreaByIdUseCase: GetLifeAreaByIdUseCase,
        private val saveVisionUseCase: SaveVisionUseCase,
    ) : ViewModel() {
        private val lifeAreaId: LifeAreaId? = savedStateHandle.get<String>(KEY_LIFE_AREA_ID)?.let { LifeAreaId(it) }

        private val _state = MutableStateFlow(VisionFormUiState(lifeAreaId = lifeAreaId))
        val state: StateFlow<VisionFormUiState> = _state.asStateFlow()

        init {
            viewModelScope.launch {
                val userId = authRepository.observeUserId().first()
                if (userId == null) {
                    _state.value = _state.value.copy(isLoading = false, hasError = true)
                    return@launch
                }
                loadExisting(userId)
            }
        }

        private suspend fun loadExisting(userId: UserId) {
            val areaId = lifeAreaId
            val lifeAreaName = areaId?.let { loadLifeAreaName(userId, it) }
            val visions = (getVisionsUseCase.execute(userId).first() as? AppResult.Success)?.value.orEmpty()
            val existing = visions.firstOrNull { it.lifeAreaId == areaId }
            _state.value =
                _state.value.copy(
                    lifeAreaName = lifeAreaName,
                    existingVisionId = existing?.id,
                    content = existing?.content ?: "",
                    isLoading = false,
                )
        }

        private suspend fun loadLifeAreaName(
            userId: UserId,
            areaId: LifeAreaId,
        ): String? = (getLifeAreaByIdUseCase.execute(userId, areaId) as? AppResult.Success)?.value?.name

        fun onContentChanged(value: String) {
            _state.value = _state.value.copy(content = value, hasError = false)
        }

        fun save() {
            val current = _state.value
            if (current.isSubmitting || current.isLoading) return
            _state.value = current.copy(isSubmitting = true, hasError = false)
            viewModelScope.launch {
                val userId = authRepository.observeUserId().first()
                if (userId == null) {
                    _state.value = _state.value.copy(isSubmitting = false, hasError = true)
                    return@launch
                }
                val command =
                    SaveVisionCommand(
                        userId = userId,
                        visionId = current.existingVisionId,
                        lifeAreaId = current.lifeAreaId,
                        content = current.content.trim(),
                    )
                _state.value =
                    when (saveVisionUseCase.execute(command)) {
                        is AppResult.Success -> _state.value.copy(isSubmitting = false, saved = true)
                        is AppResult.Failure -> _state.value.copy(isSubmitting = false, hasError = true)
                    }
            }
        }
    }
