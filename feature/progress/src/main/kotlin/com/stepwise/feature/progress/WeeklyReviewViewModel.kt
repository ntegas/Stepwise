package com.stepwise.feature.progress

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.stepwise.core.calculation.PaceForecastResult
import com.stepwise.core.calculation.PaceStatus
import com.stepwise.core.calculation.PeriodRange
import com.stepwise.core.common.AppResult
import com.stepwise.core.common.Clock
import com.stepwise.core.model.Goal
import com.stepwise.core.model.LifecycleStatus
import com.stepwise.core.model.UserId
import com.stepwise.domain.repository.AuthRepository
import com.stepwise.domain.usecase.GetGoalPaceForecastUseCase
import com.stepwise.domain.usecase.GetGoalsUseCase
import com.stepwise.domain.usecase.GetLifeBalanceUseCase
import com.stepwise.domain.usecase.GetPlanRangeUseCase
import com.stepwise.domain.usecase.GetTasksUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.launch
import kotlinx.datetime.TimeZone
import javax.inject.Inject

internal sealed interface WeekState {
    data object Loading : WeekState

    data object Failed : WeekState

    data class Ready(
        val report: WeekReport,
        val advice: WeekAdvice?,
    ) : WeekState
}

internal data class WeekAdvice(
    val goal: Goal,
    val pace: PaceForecastResult.OnTrack,
)

@HiltViewModel
class WeeklyReviewViewModel
    @Inject
    constructor(
        private val auth: AuthRepository,
        private val clock: Clock,
        private val balance: GetLifeBalanceUseCase,
        private val plan: GetPlanRangeUseCase,
        private val tasks: GetTasksUseCase,
        private val goalReview: WeeklyGoalReview,
    ) : ViewModel() {
        private val current = MutableStateFlow<WeekState>(WeekState.Loading)
        internal val state = current.asStateFlow()
        private var request: Job? = null

        @OptIn(ExperimentalCoroutinesApi::class)
        fun refresh() {
            request?.cancel()
            request =
                viewModelScope.launch {
                    current.value = WeekState.Loading
                    auth
                        .observeUserId()
                        .mapLatest { owner -> if (owner == null) WeekState.Failed else review(owner) }
                        .catch { emit(WeekState.Failed) }
                        .collect { current.value = it }
                }
        }

        private suspend fun review(owner: UserId): WeekState {
            val zone = TimeZone.currentSystemDefault()
            val week = PeriodRange.week(clock.todayIn(zone))
            val overview = balance.execute(owner, week)
            val agenda = plan.execute(owner, checkNotNull(week.start)..week.end).first()
            val actions = tasks.execute(owner).first()
            val targets = goalReview.activeGoals(owner) ?: return WeekState.Failed
            return if (overview !is AppResult.Success ||
                agenda !is AppResult.Success ||
                actions !is AppResult.Success
            ) {
                WeekState.Failed
            } else {
                val report = weekReport(overview.value, agenda.value, actions.value, targets.map { it.id }.toSet())
                WeekState.Ready(report, goalReview.suggestion(owner, targets, zone))
            }
        }
    }

class WeeklyGoalReview
    @Inject
    constructor(
        private val goals: GetGoalsUseCase,
        private val forecast: GetGoalPaceForecastUseCase,
    ) {
        internal suspend fun activeGoals(owner: UserId): List<Goal>? =
            (goals.execute(owner).first() as? AppResult.Success)?.value?.filter { it.status == LifecycleStatus.ACTIVE }

        internal suspend fun suggestion(
            owner: UserId,
            active: List<Goal>,
            zone: TimeZone,
        ): WeekAdvice? {
            for (goal in active.filter { it.deadline != null }.sortedBy { it.deadline }) {
                val result = forecast.execute(owner, goal.id, zone)
                val pace = (result as? AppResult.Success)?.value as? PaceForecastResult.OnTrack
                if (pace?.status == PaceStatus.BEHIND) return WeekAdvice(goal, pace)
            }
            return null
        }
    }
