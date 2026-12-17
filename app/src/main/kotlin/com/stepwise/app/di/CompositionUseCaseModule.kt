package com.stepwise.app.di

import com.stepwise.core.common.Clock
import com.stepwise.core.common.DomainEventBus
import com.stepwise.core.common.IdGenerator
import com.stepwise.core.database.StepwiseDatabase
import com.stepwise.data.repository.RoomCompositionBatchTransaction
import com.stepwise.data.repository.RoomCompositionUndoRepository
import com.stepwise.domain.repository.CompositionBatchTransaction
import com.stepwise.domain.repository.CompositionRepository
import com.stepwise.domain.repository.CompositionUndoRepository
import com.stepwise.domain.repository.MetricRepository
import com.stepwise.domain.repository.RecurrenceOccurrenceRepository
import com.stepwise.domain.repository.SessionRepository
import com.stepwise.domain.usecase.CompleteCompositionDayUseCase
import com.stepwise.domain.usecase.CompleteOccurrenceUseCase
import com.stepwise.domain.usecase.DeleteSessionUseCase
import com.stepwise.domain.usecase.GetCompositionDayUseCase
import com.stepwise.domain.usecase.GetCompositionOutcomeUseCase
import com.stepwise.domain.usecase.GetRoutineDaysUseCase
import com.stepwise.domain.usecase.MarkRoutineChildUseCase
import com.stepwise.domain.usecase.ResolveOccurrencesUseCase
import com.stepwise.domain.usecase.RoutinePlannedTime
import com.stepwise.domain.usecase.SaveRoutineUseCase
import com.stepwise.domain.usecase.ShiftRoutineScheduleUseCase
import com.stepwise.domain.usecase.UndoCompositionCompletionUseCase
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
    fun provideCompositionUndoRepository(database: StepwiseDatabase): CompositionUndoRepository =
        RoomCompositionUndoRepository(database.compositionUndoDao())

    @Provides
    @Suppress("LongParameterList") // Hilt supplies the same collaborators as the use case constructor.
    fun provideCompleteCompositionDayUseCase(
        getCompositionDay: GetCompositionDayUseCase,
        completeOccurrence: CompleteOccurrenceUseCase,
        sessionRepository: SessionRepository,
        transaction: CompositionBatchTransaction,
        clock: Clock,
        events: DomainEventBus,
        occurrences: RecurrenceOccurrenceRepository,
        undo: CompositionUndoRepository,
        ids: IdGenerator,
        metrics: MetricRepository,
    ): CompleteCompositionDayUseCase =
        CompleteCompositionDayUseCase(
            getCompositionDay,
            completeOccurrence,
            sessionRepository,
            transaction,
            clock,
            events,
            occurrences,
            undo,
            ids,
            RoutinePlannedTime(metrics),
        )

    @Provides
    @Suppress("LongParameterList") // Hilt supplies the same collaborators as the use case constructor.
    fun provideUndoCompositionCompletionUseCase(
        undo: CompositionUndoRepository,
        deleteSession: DeleteSessionUseCase,
        sessions: SessionRepository,
        occurrences: RecurrenceOccurrenceRepository,
        transaction: CompositionBatchTransaction,
        clock: Clock,
        events: DomainEventBus,
    ): UndoCompositionCompletionUseCase =
        UndoCompositionCompletionUseCase(undo, deleteSession, sessions, occurrences, transaction, clock, events)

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

    @Provides
    fun provideGetRoutineDaysUseCase(
        repository: CompositionRepository,
        days: GetCompositionDayUseCase,
        outcomes: GetCompositionOutcomeUseCase,
        clock: Clock,
    ): GetRoutineDaysUseCase = GetRoutineDaysUseCase(repository, days, outcomes, clock)

    @Provides
    fun provideSaveRoutineUseCase(
        repository: CompositionRepository,
        ids: IdGenerator,
        events: DomainEventBus,
    ): SaveRoutineUseCase = SaveRoutineUseCase(repository, ids, events)

    @Provides
    @Suppress("LongParameterList")
    fun provideMarkRoutineChildUseCase(
        days: GetCompositionDayUseCase,
        complete: CompleteOccurrenceUseCase,
        sessions: SessionRepository,
        undo: CompositionUndoRepository,
        transaction: CompositionBatchTransaction,
        events: DomainEventBus,
        metrics: MetricRepository,
    ): MarkRoutineChildUseCase =
        MarkRoutineChildUseCase(days, complete, sessions, undo, transaction, events, RoutinePlannedTime(metrics))

    @Provides
    fun provideShiftRoutineScheduleUseCase(
        repository: CompositionRepository,
        transaction: CompositionBatchTransaction,
        clock: Clock,
        events: DomainEventBus,
    ): ShiftRoutineScheduleUseCase = ShiftRoutineScheduleUseCase(repository, transaction, clock, events)
}
