package com.stepwise.app.di

import com.stepwise.core.common.Clock
import com.stepwise.domain.repository.CompositionRepository
import com.stepwise.domain.repository.SessionRepository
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
