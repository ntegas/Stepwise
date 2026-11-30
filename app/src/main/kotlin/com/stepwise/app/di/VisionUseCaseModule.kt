package com.stepwise.app.di

import com.stepwise.core.common.Clock
import com.stepwise.core.common.IdGenerator
import com.stepwise.domain.repository.ActivityRepository
import com.stepwise.domain.repository.HabitRepository
import com.stepwise.domain.repository.LifeAreaRepository
import com.stepwise.domain.repository.MetricRepository
import com.stepwise.domain.repository.SessionRepository
import com.stepwise.domain.repository.TaskRepository
import com.stepwise.domain.repository.VisionRepository
import com.stepwise.domain.usecase.CreateLifeAreaUseCase
import com.stepwise.domain.usecase.EditLifeAreaUseCase
import com.stepwise.domain.usecase.GetGoalsUseCase
import com.stepwise.domain.usecase.GetLifeAreaByIdUseCase
import com.stepwise.domain.usecase.GetLifeAreasUseCase
import com.stepwise.domain.usecase.GetLifeBalanceUseCase
import com.stepwise.domain.usecase.GetLifePlanOverviewUseCase
import com.stepwise.domain.usecase.GetVisionsUseCase
import com.stepwise.domain.usecase.SaveVisionUseCase
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

/**
 * DEV-021's Vision/Life Area Use Cases - split out the same way [GoalReadUseCaseModule]/
 * [GoalWriteUseCaseModule] were, rather than growing one of those objects past detekt's
 * TooManyFunctions threshold with concerns that belong to a different :feature:* module.
 */
@Module
@InstallIn(SingletonComponent::class)
object VisionUseCaseModule {
    @Provides
    fun provideSaveVisionUseCase(
        visionRepository: VisionRepository,
        lifeAreaRepository: LifeAreaRepository,
        idGenerator: IdGenerator,
        clock: Clock,
    ): SaveVisionUseCase = SaveVisionUseCase(visionRepository, lifeAreaRepository, idGenerator, clock)

    @Provides
    fun provideGetVisionsUseCase(visionRepository: VisionRepository): GetVisionsUseCase =
        GetVisionsUseCase(visionRepository)

    @Provides
    fun provideGetLifeAreaByIdUseCase(lifeAreaRepository: LifeAreaRepository): GetLifeAreaByIdUseCase =
        GetLifeAreaByIdUseCase(lifeAreaRepository)

    @Provides
    fun provideCreateLifeAreaUseCase(
        lifeAreaRepository: LifeAreaRepository,
        idGenerator: IdGenerator,
        clock: Clock,
    ): CreateLifeAreaUseCase = CreateLifeAreaUseCase(lifeAreaRepository, idGenerator, clock)

    @Provides
    fun provideEditLifeAreaUseCase(
        lifeAreaRepository: LifeAreaRepository,
        clock: Clock,
    ): EditLifeAreaUseCase = EditLifeAreaUseCase(lifeAreaRepository, clock)

    @Provides
    fun provideGetLifePlanOverviewUseCase(
        getVisionsUseCase: GetVisionsUseCase,
        getLifeAreasUseCase: GetLifeAreasUseCase,
        getGoalsUseCase: GetGoalsUseCase,
    ): GetLifePlanOverviewUseCase = GetLifePlanOverviewUseCase(getVisionsUseCase, getLifeAreasUseCase, getGoalsUseCase)

    @Suppress("LongParameterList") // One repository per entity GetLifeBalanceUseCase reads - see its own KDoc.
    @Provides
    fun provideGetLifeBalanceUseCase(
        sessionRepository: SessionRepository,
        activityRepository: ActivityRepository,
        habitRepository: HabitRepository,
        taskRepository: TaskRepository,
        lifeAreaRepository: LifeAreaRepository,
        metricRepository: MetricRepository,
        getLifePlanOverviewUseCase: GetLifePlanOverviewUseCase,
    ): GetLifeBalanceUseCase =
        GetLifeBalanceUseCase(
            sessionRepository,
            activityRepository,
            habitRepository,
            taskRepository,
            lifeAreaRepository,
            metricRepository,
            getLifePlanOverviewUseCase,
        )
}
