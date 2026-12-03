package com.stepwise.core.common

import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow

/**
 * An event a write path just performed, for a subscriber that can't continuously collect a
 * `Flow` the way a Compose screen does (ARCHITECTURE.md §19.5) — a Glance widget redraws only
 * when something explicitly calls `GlanceAppWidget.update()`, so [WidgetRefreshCoordinator] (in
 * `:feature:widget`, DEV-028) needs a push signal rather than its own polling loop. [entityKind]
 * is a bare label (e.g. `"Session"`, `"ActiveTimer"`) rather than a typed id from `:core:model`,
 * since this module stays a dependency-free leaf (ARCHITECTURE.md §5) — every current widget
 * scope (v1 ships only `TODAY`, `ADR-020`) refreshes on any [DataChanged] regardless of which
 * entity changed, so no stronger typing is needed yet; a future per-entity widget scope can add
 * it without changing this event's shape.
 */
sealed class DomainEvent {
    data class DataChanged(
        val entityKind: String,
    ) : DomainEvent()

    data object SyncCompleted : DomainEvent()
}

/**
 * The one place `:domain` write Use Cases and `:data`'s `OutboxDrainer` publish a [DomainEvent],
 * and the one place any subscriber (currently `:feature:widget`'s `WidgetRefreshCoordinator`)
 * collects them — defined here, in `:core:common`, specifically so neither publisher needs to
 * depend on the other to share it, and a subscribing feature module reaches it through the same
 * `:core:common` dependency every feature module already has (ARCHITECTURE.md §19.5). The
 * [DomainEvent.SyncCompleted] publish call lives in `:data`'s `OutboxDrainer.drainOnce()`, not in
 * `:core:sync`'s `SyncEngine` — see that file's own KDoc for why (DEV-028: `:core:sync` has no
 * natural single "a pull/push cycle just finished" call site today, while `OutboxDrainer` already
 * has one well-defined end-of-cycle point).
 */
interface DomainEventBus {
    val events: SharedFlow<DomainEvent>

    suspend fun publish(event: DomainEvent)
}

class DomainEventBusImpl : DomainEventBus {
    private val mutableEvents = MutableSharedFlow<DomainEvent>(extraBufferCapacity = EXTRA_BUFFER_CAPACITY)

    override val events: SharedFlow<DomainEvent> = mutableEvents.asSharedFlow()

    override suspend fun publish(event: DomainEvent) {
        mutableEvents.emit(event)
    }

    private companion object {
        // A publisher (a Use Case write, a sync cycle) must never suspend waiting for a slow or
        // momentarily-absent subscriber - replay/buffer headroom, not a correctness requirement.
        const val EXTRA_BUFFER_CAPACITY = 16
    }
}
