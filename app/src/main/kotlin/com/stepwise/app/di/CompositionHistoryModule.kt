package com.stepwise.app.di

import com.stepwise.core.common.Clock
import com.stepwise.domain.usecase.GetCompositionDayUseCase
import com.stepwise.domain.usecase.GetCompositionOutcomeUseCase
import com.stepwise.domain.usecase.GetCompositionPeriodHistoryUseCase
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

@Module
@InstallIn(SingletonComponent::class)
object CompositionHistoryModule {
    @Provides
    fun provideGetCompositionPeriodHistoryUseCase(
        days: GetCompositionDayUseCase,
        outcomes: GetCompositionOutcomeUseCase,
        clock: Clock,
    ): GetCompositionPeriodHistoryUseCase = GetCompositionPeriodHistoryUseCase(days, outcomes, clock)
}
