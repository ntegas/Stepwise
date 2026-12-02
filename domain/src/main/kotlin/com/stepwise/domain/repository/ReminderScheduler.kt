package com.stepwise.domain.repository

import com.stepwise.core.model.Reminder
import com.stepwise.core.model.ReminderId
import kotlin.time.Instant

/**
 * The domain-owned reminder-scheduling boundary `ARCHITECTURE.md` §18 names — `:core:notifications`
 * is the sole implementation, so a change in Android/Play's own scheduling policy never touches
 * `:domain` or any feature module. Not a persistence interface like [ReminderRepository] (hence
 * its own file, not a CRUD method on that one) - this is "make the OS actually notify the user at
 * [firesAt]," nothing about storing [Reminder] rows.
 *
 * **[schedule] takes an already-resolved [firesAt], not a bare [Reminder]** - a deliberate,
 * disclosed narrowing of `ARCHITECTURE.md` §18's illustrative sketch (`ADR-019`): resolving a
 * reminder's next fire instant (reading `Task.time`/`RecurrenceRule.time` plus, for a recurring
 * owner, the next occurrence date) is domain logic that already lives in `:domain`
 * ([com.stepwise.domain.usecase.ScheduleReminderUseCase]); letting this interface's
 * implementation re-derive the same instant from a bare [Reminder] would duplicate that
 * resolution in two places. The implementation never imports [com.stepwise.core.model.Task]/
 * [com.stepwise.core.model.Habit]/[com.stepwise.core.model.RecurrenceRule] or touches domain
 * logic - it only ever receives a [Reminder] (for id/owner/channel) plus the instant already
 * computed for it, so `ARCHITECTURE.md` §18's actual goal (policy churn stays contained to one
 * module) is preserved exactly; only the literal parameter list differs from the sketch.
 *
 * There is deliberately no `rescheduleAll()` method here - re-arming every live [Reminder] after
 * a device reboot (`AlarmManager` alarms don't survive one) still needs the same anchor
 * resolution [schedule]'s caller already does, so that's
 * [com.stepwise.domain.usecase.RescheduleAllRemindersUseCase]'s job (reads every [Reminder] via
 * [ReminderRepository], resolves each one's anchor, calls [schedule] once per reminder), not a
 * second resolution path on this interface.
 */
interface ReminderScheduler {
    suspend fun schedule(
        reminder: Reminder,
        firesAt: Instant,
    )

    suspend fun cancel(reminderId: ReminderId)
}
