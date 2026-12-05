package com.stepwise.app.di

import com.stepwise.core.common.Clock
import com.stepwise.core.common.DomainEventBus
import com.stepwise.core.database.StepwiseDatabase
import com.stepwise.data.repository.RoomCompositionBatchTransaction
import com.stepwise.domain.repository.CompositionBatchTransaction
import com.stepwise.domain.repository.CompositionRepository
import com.stepwise.domain.repository.SessionRepository
import com.stepwise.domain.usecase.CompleteCompositionDayUseCase
import com.stepwise.domain.usecase.CompleteOccurrenceUseCase
import com.stepwise.domain.usecase.GetCompositionDayUseCase
import com.stepwise.domain.usecase.GetCompositionOutcomeUseCase
import com.stepwise.domain.usecase.ResolveOccurrencesUseCase
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

@Module
@InstallIn(SingletonComponent::class)
object CompositionUseCaseModule {
    @Provides
    fun provideCompositionBatchTransaction(database: StepwiseDatabase): CompositionBatchTransaction =
        RoomCompositionBatchTransaction(database)

    @Provides
    @Suppress("LongParameterList") // Hilt supplies the same collaborators as the use case constructor.
    fun provideCompleteCompositionDayUseCase(
        getCompositionDay: GetCompositionDayUseCase,
        completeOccurrence: CompleteOccurrenceUseCase,
        sessionRepository: SessionRepository,
        transaction: CompositionBatchTransaction,
        clock: Clock,
        events: DomainEventBus,
    ): CompleteCompositionDayUseCase =
        CompleteCompositionDayUseCase(
            getCompositionDay,
            completeOccurrence,
            sessionRepository,
            transaction,
            clock,
            events,
        )

    @Provides
    fun provideGetCompositionDayUseCase(
        repository: CompositionRepository,
        resolveOccurrences: ResolveOccurrencesUseCase,
    ): GetCompositionDayUseCase = GetCompositionDayUseCase(repository, resolveOccurrences)

    @Provides
    fun provideGetCompositionOutcomeUseCase(
        getCompositionDay: GetCompositionDayUseCase,
        sessionRepository: SessionRepository,
        clock: Clock,
    ): GetCompositionOutcomeUseCase = GetCompositionOutcomeUseCase(getCompositionDay, sessionRepository, clock)
}
