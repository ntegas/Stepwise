package com.stepwise.feature.vision

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.stepwise.core.common.AppResult
import com.stepwise.core.model.LifeArea
import com.stepwise.domain.repository.AuthRepository
import com.stepwise.domain.usecase.GetLifeAreasUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * The Life Area management list (`/ROADMAP.md` DEV-021) — reactively driven by
 * [GetLifeAreasUseCase], the same reactivity [GoalsListViewModel][com.stepwise.feature.goals.GoalsListViewModel]
 * already established.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class LifeAreaListViewModel
    @Inject
    constructor(
        private val authRepository: AuthRepository,
        private val getLifeAreasUseCase: GetLifeAreasUseCase,
    ) : ViewModel() {
        private val _state = MutableStateFlow<LifeAreaListUiState>(LifeAreaListUiState.Loading)
        val state: StateFlow<LifeAreaListUiState> = _state.asStateFlow()

        init {
            viewModelScope.launch {
                authRepository
                    .observeUserId()
                    .flatMapLatest { userId ->
                        if (userId == null) {
                            flowOf<AppResult<List<LifeArea>>?>(null)
                        } else {
                            getLifeAreasUseCase.execute(userId)
                        }
                    }.collect { result -> _state.value = result.toUiState() }
            }
        }

        private fun AppResult<List<LifeArea>>?.toUiState(): LifeAreaListUiState =
            when (this) {
                null -> LifeAreaListUiState.SignedOut
                is AppResult.Success -> value.toContentState()
                is AppResult.Failure -> LifeAreaListUiState.Error
            }

        private fun List<LifeArea>.toContentState(): LifeAreaListUiState.Content =
            LifeAreaListUiState.Content(
                active = filterNot { it.archived }.sortedBy { it.sortOrder },
                archived = filter { it.archived }.sortedBy { it.sortOrder },
            )
    }
