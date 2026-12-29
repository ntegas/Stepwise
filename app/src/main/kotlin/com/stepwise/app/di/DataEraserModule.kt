package com.stepwise.app.di

import com.stepwise.core.common.DispatcherProvider
import com.stepwise.core.database.StepwiseDatabase
import com.stepwise.data.repository.LocalDataEraserImpl
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

/**
 * Split out of [RepositoryModule] purely to keep `provideLocalDataEraser`'s own parameter count
 * under detekt's `LongParameterList` threshold - [LocalDataEraserImpl] has no `@Inject`
 * constructor (`:data` is manually wired from `:app`, same convention as `:domain`), so Hilt
 * needs an explicit `@Provides` for it somewhere; this one extra function would have pushed
 * [RepositoryModule] to its own `TooManyFunctions` threshold too.
 */
@Module
@InstallIn(SingletonComponent::class)
object DataEraserModule {
    @Provides
    internal fun provideLocalDataEraserImpl(
        database: StepwiseDatabase,
        dispatchers: DispatcherProvider,
    ): LocalDataEraserImpl = LocalDataEraserImpl(database, dispatchers)
}
