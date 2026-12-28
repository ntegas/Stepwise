package com.stepwise.app.di

import com.stepwise.core.common.Clock
import com.stepwise.core.common.DomainEventBus
import com.stepwise.domain.repository.CompositionBatchTransaction
import com.stepwise.domain.repository.CompositionRepository
import com.stepwise.domain.repository.SessionRepository
import com.stepwise.domain.usecase.GetCompositionDayUseCase
import com.stepwise.domain.usecase.ManageRoutineScheduleUseCase
import com.stepwise.domain.usecase.ShiftRoutineScheduleUseCase
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

@Module
@InstallIn(SingletonComponent::class)
object RoutineManagementModule {
    @Provides
    @Suppress("LongParameterList")
    fun provideManageRoutineSchedule(
        compositions: CompositionRepository,
        days: GetCompositionDayUseCase,
        sessions: SessionRepository,
        transaction: CompositionBatchTransaction,
        clock: Clock,
        events: DomainEventBus,
        shift: ShiftRoutineScheduleUseCase,
    ): ManageRoutineScheduleUseCase =
        ManageRoutineScheduleUseCase(compositions, days, sessions, transaction, clock, events, shift)
}
