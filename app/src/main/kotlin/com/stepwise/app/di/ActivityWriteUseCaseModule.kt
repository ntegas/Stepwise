package com.stepwise.app.di

import com.stepwise.core.common.Clock
import com.stepwise.core.common.IdGenerator
import com.stepwise.domain.repository.ActivityRepository
import com.stepwise.domain.repository.GoalActivityLinkRepository
import com.stepwise.domain.repository.GoalRepository
import com.stepwise.domain.repository.HabitRepository
import com.stepwise.domain.repository.LifeAreaRepository
import com.stepwise.domain.repository.MetricRepository
import com.stepwise.domain.repository.SessionRepository
import com.stepwise.domain.usecase.CancelTimerUseCase
import com.stepwise.domain.usecase.CompleteOccurrenceUseCase
import com.stepwise.domain.usecase.CreateActivityUseCase
import com.stepwise.domain.usecase.CreateHabitUseCase
import com.stepwise.domain.usecase.DeleteSessionUseCase
import com.stepwise.domain.usecase.EditActivityUseCase
import com.stepwise.domain.usecase.EditHabitUseCase
import com.stepwise.domain.usecase.EditSessionUseCase
import com.stepwise.domain.usecase.GetActiveTimerUseCase
import com.stepwise.domain.usecase.LinkActivityToGoalUseCase
import com.stepwise.domain.usecase.PauseTimerUseCase
import com.stepwise.domain.usecase.ResumeTimerUseCase
import com.stepwise.domain.usecase.StartTimerUseCase
import com.stepwise.domain.usecase.StopTimerUseCase
import com.stepwise.domain.usecase.UnlinkActivityFromGoalUseCase
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

/**
 * DEV-018's Activities/Habits write-side Use Cases - split out the same way
 * [GoalWriteUseCaseModule] was at DEV-016. [ActivityReadUseCaseModule] holds the read side.
 * [LinkActivityToGoalUseCase]/[UnlinkActivityFromGoalUseCase] (DEV-012) are wired here for the
 * first time - no UI called them before this task.
 */
@Module
@InstallIn(SingletonComponent::class)
object ActivityWriteUseCaseModule {
    @Provides
    fun provideCreateActivityUseCase(
        activityRepository: ActivityRepository,
        lifeAreaRepository: LifeAreaRepository,
        idGenerator: IdGenerator,
        clock: Clock,
    ): CreateActivityUseCase = CreateActivityUseCase(activityRepository, lifeAreaRepository, idGenerator, clock)

    @Provides
    fun provideEditActivityUseCase(
        activityRepository: ActivityRepository,
        lifeAreaRepository: LifeAreaRepository,
        clock: Clock,
    ): EditActivityUseCase = EditActivityUseCase(activityRepository, lifeAreaRepository, clock)

    @Provides
    fun provideCreateHabitUseCase(
        habitRepository: HabitRepository,
        activityRepository: ActivityRepository,
        metricRepository: MetricRepository,
        idGenerator: IdGenerator,
        clock: Clock,
    ): CreateHabitUseCase =
        CreateHabitUseCase(habitRepository, activityRepository, metricRepository, idGenerator, clock)

    @Provides
    fun provideEditHabitUseCase(
        habitRepository: HabitRepository,
        activityRepository: ActivityRepository,
        metricRepository: MetricRepository,
        clock: Clock,
    ): EditHabitUseCase = EditHabitUseCase(habitRepository, activityRepository, metricRepository, clock)

    @Provides
    @Suppress("LongParameterList") // One repository per thing this Use Case cross-verifies ownership against.
    fun provideLinkActivityToGoalUseCase(
        activityRepository: ActivityRepository,
        habitRepository: HabitRepository,
        goalRepository: GoalRepository,
        metricRepository: MetricRepository,
        goalActivityLinkRepository: GoalActivityLinkRepository,
        idGenerator: IdGenerator,
        clock: Clock,
    ): LinkActivityToGoalUseCase =
        LinkActivityToGoalUseCase(
            activityRepository,
            habitRepository,
            goalRepository,
            metricRepository,
            goalActivityLinkRepository,
            idGenerator,
            clock,
        )

    @Provides
    fun provideUnlinkActivityFromGoalUseCase(
        goalRepository: GoalRepository,
        goalActivityLinkRepository: GoalActivityLinkRepository,
        clock: Clock,
    ): UnlinkActivityFromGoalUseCase = UnlinkActivityFromGoalUseCase(goalRepository, goalActivityLinkRepository, clock)

    // EditSessionUseCase/DeleteSessionUseCase (DEV-009) are wired here for the first time - no UI
    // called them before this task's "edit/delete recompute" Session-history actions.
    @Provides
    fun provideEditSessionUseCase(
        sessionRepository: SessionRepository,
        clock: Clock,
    ): EditSessionUseCase = EditSessionUseCase(sessionRepository, clock)

    @Provides
    fun provideDeleteSessionUseCase(
        sessionRepository: SessionRepository,
        clock: Clock,
    ): DeleteSessionUseCase = DeleteSessionUseCase(sessionRepository, clock)

    // Timer (DEV-026, ADR-012/ADR-018) - wired here for the first time, alongside the rest of
    // this module's Activity-scoped write Use Cases (Timer is Activity-only, PRODUCT_CANON.md
    // §34).
    @Provides
    fun provideGetActiveTimerUseCase(sessionRepository: SessionRepository): GetActiveTimerUseCase =
        GetActiveTimerUseCase(sessionRepository)

    @Provides
    fun provideStartTimerUseCase(
        activityRepository: ActivityRepository,
        sessionRepository: SessionRepository,
        idGenerator: IdGenerator,
        clock: Clock,
    ): StartTimerUseCase = StartTimerUseCase(activityRepository, sessionRepository, idGenerator, clock)

    @Provides
    fun providePauseTimerUseCase(
        sessionRepository: SessionRepository,
        clock: Clock,
    ): PauseTimerUseCase = PauseTimerUseCase(sessionRepository, clock)

    @Provides
    fun provideResumeTimerUseCase(
        sessionRepository: SessionRepository,
        clock: Clock,
    ): ResumeTimerUseCase = ResumeTimerUseCase(sessionRepository, clock)

    @Provides
    fun provideStopTimerUseCase(
        sessionRepository: SessionRepository,
        completeOccurrenceUseCase: CompleteOccurrenceUseCase,
        clock: Clock,
    ): StopTimerUseCase = StopTimerUseCase(sessionRepository, completeOccurrenceUseCase, clock)

    @Provides
    fun provideCancelTimerUseCase(
        sessionRepository: SessionRepository,
        deleteSessionUseCase: DeleteSessionUseCase,
    ): CancelTimerUseCase = CancelTimerUseCase(sessionRepository, deleteSessionUseCase)
}
