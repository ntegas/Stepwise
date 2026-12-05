package com.stepwise.app.di

import com.stepwise.domain.repository.CompositionRepository
import com.stepwise.domain.usecase.GetCompositionDayUseCase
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
}
