package com.stepwise.app.di

import com.stepwise.core.common.Clock
import com.stepwise.domain.repository.GoalActivityLinkRepository
import com.stepwise.domain.repository.GoalRepository
import com.stepwise.domain.repository.MetricRepository
import com.stepwise.domain.repository.MilestoneRepository
import com.stepwise.domain.repository.SessionRepository
import com.stepwise.domain.repository.TaskRepository
import com.stepwise.domain.usecase.GetActivityStatsUseCase
import com.stepwise.domain.usecase.GetGoalPaceForecastUseCase
import com.stepwise.domain.usecase.GetGoalProgressUseCase
import com.stepwise.domain.usecase.GetLifetimePracticeHoursUseCase
import com.stepwise.domain.usecase.GetMetricsUseCase
import com.stepwise.domain.usecase.GetSessionHistoryPageUseCase
import com.stepwise.domain.usecase.GetSessionHistoryUseCase
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

/**
 * DEV-024's Progress tab (`/PRODUCT_CANON.md` §72) - the first UI-facing consumer of
 * [GetGoalProgressUseCase]/[GetActivityStatsUseCase]/[GetGoalPaceForecastUseCase], built at
 * DEV-019/DEV-020 with no caller yet (both Use Cases' own KDoc disclosed this explicitly rather
 * than claim UI coverage that didn't exist). [GetLifeBalanceUseCase] is deliberately not
 * re-provided here - it already has a provider in `VisionUseCaseModule` (DEV-022), and a Dagger
 * binding is global across modules, not per-consumer; adding a second provider for the same type
 * would be a duplicate binding, not a correctly-scoped one.
 */
@Module
@InstallIn(SingletonComponent::class)
object ProgressUseCaseModule {
    @Provides
    fun provideGetSessionHistoryPageUseCase(sessionRepository: SessionRepository): GetSessionHistoryPageUseCase =
        GetSessionHistoryPageUseCase(sessionRepository)

    @Provides
    fun provideGetActivityStatsUseCase(
        getSessionHistoryUseCase: GetSessionHistoryUseCase,
        sessionRepository: SessionRepository,
    ): GetActivityStatsUseCase = GetActivityStatsUseCase(getSessionHistoryUseCase, sessionRepository)

    @Provides
    @Suppress("LongParameterList") // One parameter per GetGoalProgressUseCase constructor arg - see its own KDoc.
    fun provideGetGoalProgressUseCase(
        goalRepository: GoalRepository,
        milestoneRepository: MilestoneRepository,
        goalActivityLinkRepository: GoalActivityLinkRepository,
        sessionRepository: SessionRepository,
        taskRepository: TaskRepository,
        metrics: MetricRepository,
    ): GetGoalProgressUseCase =
        GetGoalProgressUseCase(
            goalRepository,
            milestoneRepository,
            goalActivityLinkRepository,
            sessionRepository,
            taskRepository,
            metrics,
        )

    @Provides
    fun provideGetGoalPaceForecastUseCase(
        goalRepository: GoalRepository,
        getGoalProgressUseCase: GetGoalProgressUseCase,
        clock: Clock,
    ): GetGoalPaceForecastUseCase = GetGoalPaceForecastUseCase(goalRepository, getGoalProgressUseCase, clock)

    @Provides
    fun provideGetLifetimePracticeHoursUseCase(
        sessionRepository: SessionRepository,
        getMetricsUseCase: GetMetricsUseCase,
    ): GetLifetimePracticeHoursUseCase = GetLifetimePracticeHoursUseCase(sessionRepository, getMetricsUseCase)
}
