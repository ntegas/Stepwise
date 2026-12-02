package com.stepwise.app.di

import android.content.Context
import androidx.work.WorkManager
import com.stepwise.core.common.Clock
import com.stepwise.core.common.IdGenerator
import com.stepwise.core.notifications.ReminderSchedulerImpl
import com.stepwise.domain.repository.HabitRepository
import com.stepwise.domain.repository.RecurrenceRuleRepository
import com.stepwise.domain.repository.ReminderRepository
import com.stepwise.domain.repository.ReminderScheduler
import com.stepwise.domain.repository.TaskRepository
import com.stepwise.domain.usecase.CancelReminderUseCase
import com.stepwise.domain.usecase.RescheduleAllRemindersUseCase
import com.stepwise.domain.usecase.ResolveOccurrencesUseCase
import com.stepwise.domain.usecase.ScheduleReminderUseCase
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent

/**
 * DEV-027's [ReminderScheduler] binding plus the Reminder Use Cases it feeds (`ADR-019`) - split
 * out from [TaskUseCaseModule]/[RepositoryModule] since neither owns the `:core:notifications`
 * dependency this file is the only one in `:app/di` that needs.
 */
@Module
@InstallIn(SingletonComponent::class)
object ReminderUseCaseModule {
    @Provides
    fun provideWorkManager(
        @ApplicationContext context: Context,
    ): WorkManager = WorkManager.getInstance(context)

    @Provides
    fun provideReminderScheduler(
        @ApplicationContext context: Context,
        workManager: WorkManager,
        clock: Clock,
    ): ReminderScheduler = ReminderSchedulerImpl(context, workManager, clock)

    @Provides
    @Suppress("LongParameterList") // One parameter per ScheduleReminderUseCase constructor arg - see its own KDoc.
    fun provideScheduleReminderUseCase(
        reminderRepository: ReminderRepository,
        reminderScheduler: ReminderScheduler,
        taskRepository: TaskRepository,
        habitRepository: HabitRepository,
        recurrenceRuleRepository: RecurrenceRuleRepository,
        resolveOccurrencesUseCase: ResolveOccurrencesUseCase,
        idGenerator: IdGenerator,
        clock: Clock,
    ): ScheduleReminderUseCase =
        ScheduleReminderUseCase(
            reminderRepository,
            reminderScheduler,
            taskRepository,
            habitRepository,
            recurrenceRuleRepository,
            resolveOccurrencesUseCase,
            idGenerator,
            clock,
        )

    @Provides
    fun provideCancelReminderUseCase(
        reminderRepository: ReminderRepository,
        reminderScheduler: ReminderScheduler,
        clock: Clock,
    ): CancelReminderUseCase = CancelReminderUseCase(reminderRepository, reminderScheduler, clock)

    @Provides
    fun provideRescheduleAllRemindersUseCase(
        reminderRepository: ReminderRepository,
        scheduleReminderUseCase: ScheduleReminderUseCase,
    ): RescheduleAllRemindersUseCase = RescheduleAllRemindersUseCase(reminderRepository, scheduleReminderUseCase)
}
