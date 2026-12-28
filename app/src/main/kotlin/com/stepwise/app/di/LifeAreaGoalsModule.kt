package com.stepwise.app.di

import com.stepwise.domain.repository.ActivityRepository
import com.stepwise.domain.repository.GoalActivityLinkRepository
import com.stepwise.domain.repository.GoalRepository
import com.stepwise.domain.repository.HabitRepository
import com.stepwise.domain.repository.LifeAreaRepository
import com.stepwise.domain.repository.TaskRepository
import com.stepwise.domain.usecase.GetLifeAreaGoalsUseCase
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

@Module
@InstallIn(SingletonComponent::class)
object LifeAreaGoalsModule {
    @Provides
    @Suppress("LongParameterList") // One repository per established relationship or source.
    fun provideGetLifeAreaGoalsUseCase(
        areas: LifeAreaRepository,
        goals: GoalRepository,
        tasks: TaskRepository,
        activities: ActivityRepository,
        habits: HabitRepository,
        links: GoalActivityLinkRepository,
    ): GetLifeAreaGoalsUseCase = GetLifeAreaGoalsUseCase(areas, goals, tasks, activities, habits, links)
}
