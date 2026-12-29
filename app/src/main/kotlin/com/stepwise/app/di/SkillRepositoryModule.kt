package com.stepwise.app.di

import com.stepwise.core.database.SkillDao
import com.stepwise.core.database.SkillSourceDao
import com.stepwise.data.repository.SkillRepositoryImpl
import com.stepwise.data.repository.SkillSourceRepositoryImpl
import com.stepwise.domain.repository.SkillRepository
import com.stepwise.domain.repository.SkillSourceRepository
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

/** Binds [SkillRepository]/[SkillSourceRepository] to their `:data` impls (`ADR-029`). */
@Module
@InstallIn(SingletonComponent::class)
object SkillRepositoryModule {
    @Provides
    fun provideSkillRepository(dao: SkillDao): SkillRepository = SkillRepositoryImpl(dao)

    @Provides
    fun provideSkillSourceRepository(dao: SkillSourceDao): SkillSourceRepository = SkillSourceRepositoryImpl(dao)
}
