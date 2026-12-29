package com.stepwise.app.di

import com.stepwise.app.LocalListOrganizationStore
import com.stepwise.app.LocalProfileRepository
import com.stepwise.app.LocalTodayOrderStore
import com.stepwise.app.LocalWidgetRoutineExpansionStore
import com.stepwise.app.calendar.CalendarAwareLocalDataEraser
import com.stepwise.app.calendar.CalendarLinks
import com.stepwise.app.isLocalOnlyBuild
import com.stepwise.core.common.Clock
import com.stepwise.core.database.ActivityDao
import com.stepwise.core.database.HabitDao
import com.stepwise.core.database.RecurrenceRuleDao
import com.stepwise.core.database.ReminderDao
import com.stepwise.core.database.StepwiseDatabase
import com.stepwise.core.database.TaskDao
import com.stepwise.core.database.WidgetConfigurationDao
import com.stepwise.core.network.SupabaseAccountDeletionClient
import com.stepwise.core.network.SupabaseAuthClient
import com.stepwise.data.repository.ActivityRepositoryImpl
import com.stepwise.data.repository.AuthRepositoryImpl
import com.stepwise.data.repository.HabitRepositoryImpl
import com.stepwise.data.repository.LocalDataEraserImpl
import com.stepwise.data.repository.RecurrenceOccurrenceRepositoryImpl
import com.stepwise.data.repository.RecurrenceRuleRepositoryImpl
import com.stepwise.data.repository.ReminderRepositoryImpl
import com.stepwise.data.repository.SessionRepositoryImpl
import com.stepwise.data.repository.TaskRepositoryImpl
import com.stepwise.data.repository.WidgetConfigurationRepositoryImpl
import com.stepwise.domain.repository.ActivityRepository
import com.stepwise.domain.repository.AuthRepository
import com.stepwise.domain.repository.HabitRepository
import com.stepwise.domain.repository.LocalDataEraser
import com.stepwise.domain.repository.RecurrenceOccurrenceRepository
import com.stepwise.domain.repository.RecurrenceRuleRepository
import com.stepwise.domain.repository.ReminderRepository
import com.stepwise.domain.repository.SessionRepository
import com.stepwise.domain.repository.TaskRepository
import com.stepwise.domain.repository.WidgetConfigurationRepository
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Provider

/**
 * Binds every `:domain` repository interface the Today/execution flow (DEV-009/014/015) needs to
 * its `:data` impl. Goal/Milestone/LifeArea/Project repositories (DEV-016) live in
 * [GoalRepositoryModule] - split out once this object crossed detekt's TooManyFunctions threshold.
 */
@Module
@InstallIn(SingletonComponent::class)
object RepositoryModule {
    @Provides
    fun provideTaskRepository(dao: TaskDao): TaskRepository = TaskRepositoryImpl(dao)

    @Provides
    fun provideActivityRepository(dao: ActivityDao): ActivityRepository = ActivityRepositoryImpl(dao)

    @Provides
    fun provideHabitRepository(dao: HabitDao): HabitRepository = HabitRepositoryImpl(dao)

    @Provides
    fun provideRecurrenceRuleRepository(dao: RecurrenceRuleDao): RecurrenceRuleRepository =
        RecurrenceRuleRepositoryImpl(dao)

    @Provides
    fun provideRecurrenceOccurrenceRepository(database: StepwiseDatabase): RecurrenceOccurrenceRepository =
        RecurrenceOccurrenceRepositoryImpl(database)

    @Provides
    fun provideSessionRepository(
        database: StepwiseDatabase,
        clock: Clock,
    ): SessionRepository = SessionRepositoryImpl(database, clock)

    @Provides
    fun provideAuthRepository(
        authClient: Provider<SupabaseAuthClient>,
        accountDeletionClient: Provider<SupabaseAccountDeletionClient>,
    ): AuthRepository =
        if (isLocalOnlyBuild) {
            LocalProfileRepository
        } else {
            AuthRepositoryImpl(authClient.get(), accountDeletionClient.get())
        }

    @Provides
    fun provideReminderRepository(dao: ReminderDao): ReminderRepository = ReminderRepositoryImpl(dao)

    @Provides
    fun provideWidgetConfigurationRepository(dao: WidgetConfigurationDao): WidgetConfigurationRepository =
        WidgetConfigurationRepositoryImpl(dao)

    @Provides
    internal fun provideLocalDataEraser(
        localDataEraserImpl: LocalDataEraserImpl,
        calendarLinks: CalendarLinks,
        lists: LocalListOrganizationStore,
        todayOrder: LocalTodayOrderStore,
        widgetRoutineExpansion: LocalWidgetRoutineExpansionStore,
    ): LocalDataEraser =
        CalendarAwareLocalDataEraser(
            localDataEraserImpl,
            calendarLinks,
            lists,
            todayOrder,
            widgetRoutineExpansion,
        )
}
