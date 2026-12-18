package com.stepwise.feature.goals

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.stepwise.core.calculation.PeriodRange
import com.stepwise.core.common.AppResult
import com.stepwise.core.common.Clock
import com.stepwise.core.model.LifeAreaId
import com.stepwise.core.model.UserId
import com.stepwise.domain.repository.AuthRepository
import com.stepwise.domain.usecase.GetLifeAreaGoalsUseCase
import com.stepwise.domain.usecase.GetLifeBalanceUseCase
import com.stepwise.domain.usecase.GetLifePlanOverviewUseCase
import com.stepwise.domain.usecase.LifeAreaBalance
import com.stepwise.domain.usecase.LifeAreaGoals
import com.stepwise.domain.usecase.LifeAreaOverview
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.datetime.TimeZone
import javax.inject.Inject

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class LifeAreaGoalsViewModel
    @Inject
    constructor(
        savedStateHandle: SavedStateHandle,
        authRepository: AuthRepository,
        getLifeAreaGoals: GetLifeAreaGoalsUseCase,
        lifePlan: GetLifePlanOverviewUseCase,
        balance: GetLifeBalanceUseCase,
        clock: Clock,
    ) : ViewModel() {
        private val areaId = savedStateHandle.get<String>("lifeAreaId")?.let(::LifeAreaId)

        internal val summary =
            authRepository
                .observeUserId()
                .flatMapLatest { user ->
                    if (user == null || areaId == null) {
                        flowOf(null)
                    } else {
                        val monthly =
                            flow<LifeAreaBalance?> {
                                emit(null)
                                val month = PeriodRange.month(clock.todayIn(TimeZone.currentSystemDefault()))
                                val overview = (balance.execute(user, month) as? AppResult.Success)?.value
                                emit(overview?.areas?.firstOrNull { it.lifeArea?.id == areaId })
                            }
                        combine(lifePlan.execute(user), monthly) { plan, stats ->
                            val entries = (plan as? AppResult.Success)?.value?.areas
                            val entry = entries?.firstOrNull { it.lifeArea.id == areaId }
                            AreaSummary(user, entry, stats)
                        }
                    }
                }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(replayExpirationMillis = 0), null)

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

internal data class AreaSummary(
    val user: UserId,
    val entry: LifeAreaOverview?,
    val stats: LifeAreaBalance?,
)
