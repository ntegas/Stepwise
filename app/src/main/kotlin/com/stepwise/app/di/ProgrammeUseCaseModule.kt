package com.stepwise.app.di

import com.stepwise.core.common.Clock
import com.stepwise.core.common.DomainEventBus
import com.stepwise.core.common.IdGenerator
import com.stepwise.domain.repository.CompositionBatchTransaction
import com.stepwise.domain.repository.CompositionRepository
import com.stepwise.domain.repository.CompositionUndoRepository
import com.stepwise.domain.repository.SessionRepository
import com.stepwise.domain.usecase.CompleteOccurrenceUseCase
import com.stepwise.domain.usecase.GetCompositionDayUseCase
import com.stepwise.domain.usecase.GetCompositionOutcomeUseCase
import com.stepwise.domain.usecase.GetProgrammeDaysUseCase
import com.stepwise.domain.usecase.MarkProgrammeChildUseCase
import com.stepwise.domain.usecase.SaveProgrammeUseCase
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

/**
 * [CompositionUseCaseModule]'s own Programme (FB-W07) counterparts, split into this sibling file
 * for the same reason `TasksSearchNavGraph.kt` was split out of `StepwiseNavHost.kt` - adding
 * these here would have pushed that object's `@Provides` function count from 9 to 12, past
 * detekt's 11-function `TooManyFunctions` limit for objects.
 */
@Module
@InstallIn(SingletonComponent::class)
object ProgrammeUseCaseModule {
    @Provides
    fun provideGetProgrammeDaysUseCase(
        repository: CompositionRepository,
        days: GetCompositionDayUseCase,
        outcomes: GetCompositionOutcomeUseCase,
        clock: Clock,
    ): GetProgrammeDaysUseCase = GetProgrammeDaysUseCase(repository, days, outcomes, clock)

    @Provides
    fun provideSaveProgrammeUseCase(
        repository: CompositionRepository,
        ids: IdGenerator,
        events: DomainEventBus,
    ): SaveProgrammeUseCase = SaveProgrammeUseCase(repository, ids, events)

    @Provides
    @Suppress("LongParameterList")
    fun provideMarkProgrammeChildUseCase(
        days: GetCompositionDayUseCase,
        complete: CompleteOccurrenceUseCase,
        sessions: SessionRepository,
        undo: CompositionUndoRepository,
        transaction: CompositionBatchTransaction,
        events: DomainEventBus,
    ): MarkProgrammeChildUseCase = MarkProgrammeChildUseCase(days, complete, sessions, undo, transaction, events)
}
