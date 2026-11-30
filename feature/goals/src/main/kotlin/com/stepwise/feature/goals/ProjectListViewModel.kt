package com.stepwise.feature.goals

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.stepwise.core.common.AppResult
import com.stepwise.core.model.Project
import com.stepwise.domain.repository.AuthRepository
import com.stepwise.domain.usecase.GetProjectsUseCase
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
 * The Project management list (`/ROADMAP.md` DEV-023) — reactively driven by [GetProjectsUseCase],
 * the same reactivity [LifeAreaListViewModel] already established for its own management list.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class ProjectListViewModel
    @Inject
    constructor(
        private val authRepository: AuthRepository,
        private val getProjectsUseCase: GetProjectsUseCase,
    ) : ViewModel() {
        private val _state = MutableStateFlow<ProjectListUiState>(ProjectListUiState.Loading)
        val state: StateFlow<ProjectListUiState> = _state.asStateFlow()

        init {
            viewModelScope.launch {
                authRepository
                    .observeUserId()
                    .flatMapLatest { userId ->
                        if (userId == null) {
                            flowOf<AppResult<List<Project>>?>(null)
                        } else {
                            getProjectsUseCase.execute(userId)
                        }
                    }.collect { result -> _state.value = result.toUiState() }
            }
        }

        private fun AppResult<List<Project>>?.toUiState(): ProjectListUiState =
            when (this) {
                null -> ProjectListUiState.SignedOut
                is AppResult.Success -> value.toContentState()
                is AppResult.Failure -> ProjectListUiState.Error
            }

        private fun List<Project>.toContentState(): ProjectListUiState.Content =
            ProjectListUiState.Content(
                active = filterNot { it.archived }.sortedBy { it.title },
                archived = filter { it.archived }.sortedBy { it.title },
            )
    }
