package com.stepwise.core.common

import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals

class DomainEventBusTest {
    @Test
    fun `a published event reaches an already-subscribed collector`() =
        runTest {
            val bus: DomainEventBus = DomainEventBusImpl()
            val received = mutableListOf<DomainEvent>()
            val collector =
                launch {
                    bus.events.toList(received)
                }
            // StandardTestDispatcher queues `collector` rather than running it immediately on
            // launch - runCurrent() lets it actually reach `collect` and subscribe before the
            // next publish, or the event would be dropped for not yet having an active collector
            // (the exact SharedFlow-subscription-ordering pitfall DEV-015 already hit once).
            runCurrent()

            bus.publish(DomainEvent.DataChanged(entityKind = "Session"))
            bus.publish(DomainEvent.SyncCompleted)
            runCurrent()

            assertEquals(DomainEvent.DataChanged("Session"), received.first())
            collector.cancel()
        }

    @Test
    fun `multiple subscribers each receive the same published event`() =
        runTest {
            val bus: DomainEventBus = DomainEventBusImpl()
            val first = launch { assertEquals(DomainEvent.SyncCompleted, bus.events.first()) }
            val second = launch { assertEquals(DomainEvent.SyncCompleted, bus.events.first()) }
            runCurrent()

            bus.publish(DomainEvent.SyncCompleted)

            first.join()
            second.join()
        }

    @Test
    fun `publish never blocks even with no subscriber collecting`() =
        runTest {
            val bus: DomainEventBus = DomainEventBusImpl()

            bus.publish(DomainEvent.DataChanged(entityKind = "ActiveTimer"))
            bus.publish(DomainEvent.SyncCompleted)
        }
}
