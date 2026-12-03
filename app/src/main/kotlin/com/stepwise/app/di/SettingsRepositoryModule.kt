package com.stepwise.app.di

import com.stepwise.core.database.SettingsDao
import com.stepwise.data.repository.SettingsRepositoryImpl
import com.stepwise.domain.repository.SettingsRepository
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

/** Binds [SettingsRepository] to its `:data` impl (DEV-030, `ADR-021`). */
@Module
@InstallIn(SingletonComponent::class)
object SettingsRepositoryModule {
    @Provides
    fun provideSettingsRepository(dao: SettingsDao): SettingsRepository = SettingsRepositoryImpl(dao)
}
