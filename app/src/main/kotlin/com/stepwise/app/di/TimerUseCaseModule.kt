package com.stepwise.app.di

import com.stepwise.core.common.Clock
import com.stepwise.core.common.DomainEventBus
import com.stepwise.core.common.IdGenerator
import com.stepwise.domain.repository.ActivityRepository
import com.stepwise.domain.repository.SessionRepository
import com.stepwise.domain.usecase.CancelTimerUseCase
import com.stepwise.domain.usecase.CompleteOccurrenceUseCase
import com.stepwise.domain.usecase.DeleteSessionUseCase
import com.stepwise.domain.usecase.GetActiveTimerUseCase
import com.stepwise.domain.usecase.PauseTimerUseCase
import com.stepwise.domain.usecase.ResumeTimerUseCase
import com.stepwise.domain.usecase.StartTimerUseCase
import com.stepwise.domain.usecase.StopTimerUseCase
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

/**
 * Timer (DEV-026, `ADR-012`/`ADR-018`) Use Cases - split out of [ActivityWriteUseCaseModule]
 * (where these were first wired) once adding them there crossed detekt's `TooManyFunctions`
 * threshold for objects (CI finding), the same "a genuinely overgrown module, not a threshold
 * worth loosening" reasoning [GoalWriteUseCaseModule]/[ActivityReadUseCaseModule]'s own split
 * already established. Timer is Activity-only (`PRODUCT_CANON.md` §34), so this still lives
 * alongside [ActivityWriteUseCaseModule] in intent, just in its own file.
 */
@Module
@InstallIn(SingletonComponent::class)
object TimerUseCaseModule {
    @Provides
    fun provideGetActiveTimerUseCase(sessionRepository: SessionRepository): GetActiveTimerUseCase =
        GetActiveTimerUseCase(sessionRepository)

    @Provides
    fun provideStartTimerUseCase(
        activityRepository: ActivityRepository,
        sessionRepository: SessionRepository,
        idGenerator: IdGenerator,
        clock: Clock,
        domainEventBus: DomainEventBus,
    ): StartTimerUseCase = StartTimerUseCase(activityRepository, sessionRepository, idGenerator, clock, domainEventBus)

    @Provides
    fun providePauseTimerUseCase(
        sessionRepository: SessionRepository,
        clock: Clock,
        domainEventBus: DomainEventBus,
    ): PauseTimerUseCase = PauseTimerUseCase(sessionRepository, clock, domainEventBus)

    @Provides
    fun provideResumeTimerUseCase(
        sessionRepository: SessionRepository,
        clock: Clock,
        domainEventBus: DomainEventBus,
    ): ResumeTimerUseCase = ResumeTimerUseCase(sessionRepository, clock, domainEventBus)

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
