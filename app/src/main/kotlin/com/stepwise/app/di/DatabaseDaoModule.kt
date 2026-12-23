package com.stepwise.app.di

import com.stepwise.core.database.MetricDao
import com.stepwise.core.database.MilestoneDao
import com.stepwise.core.database.ProjectDao
import com.stepwise.core.database.ReminderDao
import com.stepwise.core.database.SettingsDao
import com.stepwise.core.database.SkillDao
import com.stepwise.core.database.SkillSourceDao
import com.stepwise.core.database.StepwiseDatabase
import com.stepwise.core.database.VisionDao
import com.stepwise.core.database.WidgetConfigurationDao
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

/**
 * The rest of [StepwiseDatabase]'s DAO providers — split out of [DatabaseModule] once that
 * object crossed detekt's TooManyFunctions threshold (DEV-021, adding [provideVisionDao]), the
 * same split [GoalReadUseCaseModule]/[GoalWriteUseCaseModule] already went through. The actual
 * `Room.databaseBuilder` call stays solely in [DatabaseModule] — this module only reads DAOs off
 * the one `@Singleton` [StepwiseDatabase] instance it provides.
 */
@Module
@InstallIn(SingletonComponent::class)
object DatabaseDaoModule {
    @Provides
    fun provideMilestoneDao(database: StepwiseDatabase): MilestoneDao = database.milestoneDao()

    @Provides
    fun provideProjectDao(database: StepwiseDatabase): ProjectDao = database.projectDao()

    @Provides
    fun provideMetricDao(database: StepwiseDatabase): MetricDao = database.metricDao()

    @Provides
    fun provideVisionDao(database: StepwiseDatabase): VisionDao = database.visionDao()

    @Provides
    fun provideReminderDao(database: StepwiseDatabase): ReminderDao = database.reminderDao()

    @Provides
    fun provideWidgetConfigurationDao(database: StepwiseDatabase): WidgetConfigurationDao =
        database.widgetConfigurationDao()

    @Provides
    fun provideSettingsDao(database: StepwiseDatabase): SettingsDao = database.settingsDao()

    @Provides
    fun provideSkillDao(database: StepwiseDatabase): SkillDao = database.skillDao()

    @Provides
    fun provideSkillSourceDao(database: StepwiseDatabase): SkillSourceDao = database.skillSourceDao()
}
