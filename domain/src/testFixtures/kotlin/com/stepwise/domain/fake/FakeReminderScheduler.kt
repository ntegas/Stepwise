package com.stepwise.domain.fake

import com.stepwise.core.model.Reminder
import com.stepwise.core.model.ReminderId
import com.stepwise.domain.repository.ReminderScheduler
import kotlin.time.Instant

/**
 * Records every [schedule]/[cancel] call instead of touching any real OS mechanism - a Use Case
 * test asserts against [scheduled]/[cancelled] rather than mocking `AlarmManager`.
 */
class FakeReminderScheduler : ReminderScheduler {
    val scheduled = mutableListOf<Pair<Reminder, Instant>>()
    val cancelled = mutableListOf<ReminderId>()

    override suspend fun schedule(
        reminder: Reminder,
        firesAt: Instant,
    ) {
        scheduled += reminder to firesAt
    }

    override suspend fun cancel(reminderId: ReminderId) {
        cancelled += reminderId
    }
}
