package com.stepwise.app.di

import com.stepwise.core.common.Clock
import com.stepwise.core.common.IdGenerator
import com.stepwise.domain.repository.ActivityRepository
import com.stepwise.domain.repository.CompositionBatchTransaction
import com.stepwise.domain.repository.HabitRepository
import com.stepwise.domain.repository.RecurrenceOccurrenceRepository
import com.stepwise.domain.repository.RecurrenceRuleRepository
import com.stepwise.domain.repository.TaskRepository
import com.stepwise.domain.usecase.CreateRecurrenceRuleUseCase
import com.stepwise.domain.usecase.CreateTaskUseCase
import com.stepwise.domain.usecase.EditTaskUseCase
import com.stepwise.domain.usecase.SaveTaskWeekdaysUseCase
import com.stepwise.domain.usecase.ShiftFutureOccurrencesUseCase
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

@Module
@InstallIn(SingletonComponent::class)
object TaskRecurrenceModule {
    @Provides
    @Suppress("LongParameterList") // Matches the existing canonical recurrence writer.
    fun provideCreateRecurrenceRuleUseCase(
        tasks: TaskRepository,
        activities: ActivityRepository,
        habits: HabitRepository,
        rules: RecurrenceRuleRepository,
        ids: IdGenerator,
        clock: Clock,
    ): CreateRecurrenceRuleUseCase = CreateRecurrenceRuleUseCase(tasks, activities, habits, rules, ids, clock)

    @Provides
    @Suppress("LongParameterList") // Matches the task scheduling coordinator.
    fun provideSaveTaskWeekdaysUseCase(
        tasks: TaskRepository,
        rules: RecurrenceRuleRepository,
        occurrences: RecurrenceOccurrenceRepository,
        createTask: CreateTaskUseCase,
        editTask: EditTaskUseCase,
        createRule: CreateRecurrenceRuleUseCase,
        transaction: CompositionBatchTransaction,
        clock: Clock,
    ): SaveTaskWeekdaysUseCase =
        SaveTaskWeekdaysUseCase(tasks, rules, occurrences, createTask, editTask, createRule, transaction, clock)

    @Provides
    fun provideShiftFutureOccurrencesUseCase(
        rules: RecurrenceRuleRepository,
        ids: IdGenerator,
        clock: Clock,
        transaction: CompositionBatchTransaction,
    ): ShiftFutureOccurrencesUseCase = ShiftFutureOccurrencesUseCase(rules, ids, clock, transaction)
}
