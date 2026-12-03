package com.stepwise.feature.widget

import android.content.Context
import androidx.glance.appwidget.updateAll
import com.stepwise.core.common.DomainEventBus
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import javax.inject.Inject

/**
 * The one place a [com.stepwise.core.common.DomainEvent] becomes a Widget refresh
 * (`ARCHITECTURE.md` §19.5, DEV-028) — [start] is called once from `StepwiseApplication.onCreate()`
 * (DI wiring, `:app`), not per-widget-instance: [updateAll] already re-renders every currently
 * placed [StepwiseGlanceWidget] instance in one call, so a single long-lived subscriber covers
 * all of them, and every [com.stepwise.core.common.DomainEvent] case triggers the identical
 * refresh today — v1 has exactly one widget scope ([com.stepwise.core.model.WidgetScope.Today],
 * `ADR-020`), so there is nothing yet for a per-event-type branch to distinguish.
 *
 * Also the coarse `updatePeriodMillis` safety net (§19.5) this class does *not* implement:
 * that one is declared entirely in `stepwise_widget_info.xml` and handled by Android's own
 * AppWidget host, needing no Kotlin code here at all.
 */
class WidgetRefreshCoordinator
    @Inject
    constructor(
        @ApplicationContext private val context: Context,
        private val domainEventBus: DomainEventBus,
        private val widget: StepwiseGlanceWidget,
    ) {
        fun start() {
            domainEventBus.events
                .onEach { widget.updateAll(context) }
                // DEV-028 review (logic, HIGH): a SharedFlow collector that throws cancels
                // itself permanently - one bad updateAll() (e.g. no placed widget instance left,
                // or a transient render failure) would otherwise silently end all future widget
                // refresh for the rest of the process's life, with nothing to restart it. Caught
                // and dropped, not retried: the next DomainEvent (there is always another write
                // or sync cycle soon) naturally re-triggers a fresh updateAll() attempt.
                .catch { }
                .launchIn(CoroutineScope(SupervisorJob() + Dispatchers.Default))
        }
    }
