package com.stepwise.app.di

import com.stepwise.app.LocalProfileRepository
import com.stepwise.domain.repository.AuthRepository
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

@Module
@InstallIn(SingletonComponent::class)
object LocalAuthModule {
    @Provides
    fun provideAuthRepository(): AuthRepository = LocalProfileRepository
}
