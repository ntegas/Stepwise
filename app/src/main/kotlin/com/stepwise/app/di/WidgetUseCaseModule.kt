package com.stepwise.app.di

import com.stepwise.app.LocalWidgetRoutineExpansionStore
import com.stepwise.domain.repository.ActivityRepository
import com.stepwise.domain.repository.HabitRepository
import com.stepwise.domain.repository.TaskRepository
import com.stepwise.domain.usecase.ExecutableTitles
import com.stepwise.feature.widget.WidgetRoutineExpansionStore
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

/**
 * Device-local Home Screen Widget state (plan §3) - the same device-local-store shape
 * [TaskUseCaseModule] already binds for [com.stepwise.feature.today.TodayOrderStore], split into
 * its own module instead of growing [TaskUseCaseModule]/[RepositoryModule], both already at
 * detekt's own `TooManyFunctions` threshold.
 *
 * [provideExecutableTitles] lives here, not in `CompositionUseCaseModule` where every one of its
 * other consumers' providers sits, purely because that module was already at the same threshold -
 * [ExecutableTitles] itself has nothing to do with widgets.
 */
@Module
@InstallIn(SingletonComponent::class)
object WidgetUseCaseModule {
    @Provides
    internal fun provideWidgetRoutineExpansionStore(
        store: LocalWidgetRoutineExpansionStore,
    ): WidgetRoutineExpansionStore = store

    @Provides
    fun provideExecutableTitles(
        activities: ActivityRepository,
        habits: HabitRepository,
        tasks: TaskRepository,
    ): ExecutableTitles = ExecutableTitles(activities, habits, tasks)
}
