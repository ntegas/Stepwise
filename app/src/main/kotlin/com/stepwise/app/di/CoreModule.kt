package com.stepwise.app.di

import com.stepwise.core.common.Clock
import com.stepwise.core.common.DispatcherProvider
import com.stepwise.core.common.DomainEventBus
import com.stepwise.core.common.DomainEventBusImpl
import com.stepwise.core.common.IdGenerator
import com.stepwise.core.common.StandardDispatcherProvider
import com.stepwise.core.common.SystemClock
import com.stepwise.core.common.UuidIdGenerator
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

/**
 * `@Provides`, not `@Inject`-constructed - neither `SystemClock`/`UuidIdGenerator` nor any other
 * `:domain`/`:data` type anywhere in this app ever carries a Hilt annotation (DEVELOPMENT_PROTOCOL.md's
 * module-boundary rule: no DI-framework type crosses into business logic). Every binding in
 * `:app/.../di` exists for exactly this reason - the composition root is the one place framework
 * wiring is allowed to live.
 */
@Module
@InstallIn(SingletonComponent::class)
object CoreModule {
    @Provides
    fun provideClock(): Clock = SystemClock()

    @Provides
    fun provideIdGenerator(): IdGenerator = UuidIdGenerator()

    // DEV-030: scaffolded at DEV-001 (DispatcherProvider.kt's own KDoc) but never wired until
    // LocalDataEraserImpl became its first real caller - see that class's own KDoc for why.
    @Provides
    fun provideDispatcherProvider(): DispatcherProvider = StandardDispatcherProvider()

    // @Singleton, unlike Clock/IdGenerator above: every :domain write Use Case that publishes and
    // :feature:widget's WidgetRefreshCoordinator that subscribes (DEV-028, ARCHITECTURE.md §19.5)
    // must share the exact same SharedFlow instance, or a publish from one injection site would
    // never reach a subscriber collecting from a different one.
    @Provides
    @Singleton
    fun provideDomainEventBus(): DomainEventBus = DomainEventBusImpl()
}
