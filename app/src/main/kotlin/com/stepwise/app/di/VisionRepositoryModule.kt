package com.stepwise.app.di

import com.stepwise.core.database.VisionDao
import com.stepwise.data.repository.VisionRepositoryImpl
import com.stepwise.domain.repository.VisionRepository
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

/**
 * Binds [VisionRepository] to its `:data` impl (DEV-021). [LifeAreaRepository] is already bound
 * in [GoalRepositoryModule] (DEV-016) — not repeated here, Hilt rejects a duplicate binding.
 */
@Module
@InstallIn(SingletonComponent::class)
object VisionRepositoryModule {
    @Provides
    fun provideVisionRepository(dao: VisionDao): VisionRepository = VisionRepositoryImpl(dao)
}
