package com.stepwise.feature.goals

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.stepwise.core.common.AppResult
import com.stepwise.core.model.LifeAreaId
import com.stepwise.domain.repository.AuthRepository
import com.stepwise.domain.usecase.GetLifeAreaGoalsUseCase
import com.stepwise.domain.usecase.LifeAreaGoals
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class LifeAreaGoalsViewModel
    @Inject
    constructor(
        savedStateHandle: SavedStateHandle,
        authRepository: AuthRepository,
        getLifeAreaGoals: GetLifeAreaGoalsUseCase,
    ) : ViewModel() {
        private val areaId = savedStateHandle.get<String>("lifeAreaId")?.let(::LifeAreaId)

        val state: StateFlow<AppResult<LifeAreaGoals?>?> =
            authRepository
                .observeUserId()
                .flatMapLatest { userId ->
                    if (userId == null || areaId == null) {
                        flowOf(AppResult.Success(null))
                    } else {
                        getLifeAreaGoals.execute(userId, areaId)
                    }
                }.stateIn(viewModelScope, SharingStarted.Lazily, null)
    }
