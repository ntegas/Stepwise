package com.stepwise.app

import android.app.Application
import androidx.hilt.work.HiltWorkerFactory
import androidx.work.Configuration
import com.stepwise.core.notifications.NotificationChannels
import com.stepwise.feature.widget.WidgetRefreshCoordinator
import dagger.hilt.android.HiltAndroidApp
import javax.inject.Inject

/**
 * The Hilt DI graph's root (DEV-015) - every `@Module` in `:app/.../di` attaches here.
 *
 * `Configuration.Provider` (DEV-027) lets [ReminderWorker][com.stepwise.core.notifications.ReminderWorker]
 * actually get constructed: without it, `WorkManager`'s default reflection-based factory has no
 * way to supply its `ReminderNotifier` dependency. The matching manifest change
 * (`androidx.work.WorkManagerInitializer` `tools:node="remove"`, per `androidx.work`'s own
 * documented `Configuration.Provider` setup) disables the automatic App Startup initializer, so
 * `WorkManager` is only ever initialized the one way - via this configuration - never twice.
 *
 * [WidgetRefreshCoordinator.start] (DEV-028) is started here, the same "wire the one long-lived
 * app-wide subscriber at process start" precedent [NotificationChannels.registerAll] already
 * set at DEV-027 - it is not per-screen or per-widget-instance, so there is no better call site
 * than the composition root's own [onCreate].
 */
@HiltAndroidApp
class StepwiseApplication :
    Application(),
    Configuration.Provider {
    @Inject
    lateinit var workerFactory: HiltWorkerFactory

    @Inject
    lateinit var widgetRefreshCoordinator: WidgetRefreshCoordinator

    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder().setWorkerFactory(workerFactory).build()

    override fun onCreate() {
        super.onCreate()
        NotificationChannels.registerAll(this)
        widgetRefreshCoordinator.start()
    }
}
