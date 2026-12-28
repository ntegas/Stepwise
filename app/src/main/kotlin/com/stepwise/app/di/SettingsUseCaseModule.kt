package com.stepwise.app.di

import com.stepwise.core.common.Clock
import com.stepwise.core.common.DomainEventBus
import com.stepwise.core.database.StepwiseDatabase
import com.stepwise.data.repository.CompositionRepositoryImpl
import com.stepwise.domain.repository.ActivityRepository
import com.stepwise.domain.repository.AuthRepository
import com.stepwise.domain.repository.CompositionRepository
import com.stepwise.domain.repository.GoalActivityLinkRepository
import com.stepwise.domain.repository.GoalRepository
import com.stepwise.domain.repository.HabitRepository
import com.stepwise.domain.repository.LifeAreaRepository
import com.stepwise.domain.repository.LocalDataEraser
import com.stepwise.domain.repository.MilestoneRepository
import com.stepwise.domain.repository.ProjectRepository
import com.stepwise.domain.repository.RecurrenceOccurrenceRepository
import com.stepwise.domain.repository.RecurrenceRuleRepository
import com.stepwise.domain.repository.ReminderRepository
import com.stepwise.domain.repository.SessionRepository
import com.stepwise.domain.repository.SettingsRepository
import com.stepwise.domain.repository.TaskRepository
import com.stepwise.domain.repository.VisionRepository
import com.stepwise.domain.usecase.DeleteAccountUseCase
import com.stepwise.domain.usecase.ExportUserDataUseCase
import com.stepwise.domain.usecase.GetSettingsUseCase
import com.stepwise.domain.usecase.UpdateSettingsUseCase
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

/**
 * DEV-030's Settings/Export/Account-deletion Use Cases (`ADR-021`) - split out from
 * [UseCaseModule] the same way every other feature's Use Case providers already are, since none
 * of those modules own `:domain`'s `SettingsRepository`/`AuthRepository`/`LocalDataEraser`.
 */
@Module
@InstallIn(SingletonComponent::class)
object SettingsUseCaseModule {
    @Provides
    fun provideCompositionRepository(
        database: StepwiseDatabase,
        clock: Clock,
    ): CompositionRepository = CompositionRepositoryImpl(database, clock)

    @Provides
    fun provideGetSettingsUseCase(
        settingsRepository: SettingsRepository,
        clock: Clock,
    ): GetSettingsUseCase = GetSettingsUseCase(settingsRepository, clock)

    @Provides
    fun provideUpdateSettingsUseCase(
        settingsRepository: SettingsRepository,
        clock: Clock,
        domainEventBus: DomainEventBus,
    ): UpdateSettingsUseCase = UpdateSettingsUseCase(settingsRepository, clock, domainEventBus)

    @Provides
    @Suppress("LongParameterList") // One repository per exported entity kind - see ExportUserDataUseCase's own KDoc.
    fun provideExportUserDataUseCase(
        visionRepository: VisionRepository,
        lifeAreaRepository: LifeAreaRepository,
        goalRepository: GoalRepository,
        milestoneRepository: MilestoneRepository,
        projectRepository: ProjectRepository,
        activityRepository: ActivityRepository,
        habitRepository: HabitRepository,
        taskRepository: TaskRepository,
        recurrenceRuleRepository: RecurrenceRuleRepository,
        recurrenceOccurrenceRepository: RecurrenceOccurrenceRepository,
        sessionRepository: SessionRepository,
        goalActivityLinkRepository: GoalActivityLinkRepository,
        reminderRepository: ReminderRepository,
        settingsRepository: SettingsRepository,
        clock: Clock,
        compositionRepository: CompositionRepository,
    ): ExportUserDataUseCase =
        ExportUserDataUseCase(
            visionRepository,
            lifeAreaRepository,
            goalRepository,
            milestoneRepository,
            projectRepository,
            activityRepository,
            habitRepository,
            taskRepository,
            recurrenceRuleRepository,
            recurrenceOccurrenceRepository,
            sessionRepository,
            goalActivityLinkRepository,
            reminderRepository,
            settingsRepository,
            clock,
            compositionRepository,
        )

    @Provides
    fun provideDeleteAccountUseCase(
        authRepository: AuthRepository,
        localDataEraser: LocalDataEraser,
    ): DeleteAccountUseCase = DeleteAccountUseCase(authRepository, localDataEraser)
}
