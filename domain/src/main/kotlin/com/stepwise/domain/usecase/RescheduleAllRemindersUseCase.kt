package com.stepwise.domain.usecase

import com.stepwise.core.common.AppResult
import com.stepwise.core.model.Reminder
import com.stepwise.core.model.UserId
import com.stepwise.domain.repository.ReminderRepository
import kotlinx.coroutines.flow.first
import kotlinx.datetime.TimeZone

/**
 * Re-arms every live [Reminder] the signed-in user owns (`ADR-019`, DEV-027) - called from a
 * `BOOT_COMPLETED` receiver, since `AlarmManager` alarms never survive a device reboot. Reuses
 * [ScheduleReminderUseCase.rearm] per reminder rather than re-deriving anchor resolution here -
 * the same "one entry point for this formula" reasoning [ScheduleReminderUseCase]'s own KDoc
 * states. A single reminder that fails to resolve (e.g. its owner was deleted, or its
 * [RecurrenceRule][com.stepwise.core.model.RecurrenceRule] has since ended) does not abort the
 * rest - rebooting a phone with ten stale reminders and one broken one should still re-arm the
 * other nine, not silently drop all ten; the failures are collected and returned so a caller can
 * log them, not silently swallowed either.
 */
class RescheduleAllRemindersUseCase(
    private val reminderRepository: ReminderRepository,
    private val scheduleReminderUseCase: ScheduleReminderUseCase,
) {
    suspend fun execute(
        userId: UserId,
        timeZone: TimeZone,
    ): RescheduleAllResult {
        val liveReminders = reminderRepository.observeAll(userId).first().filterNot { it.sync.isDeleted }
        var rearmed = 0
        val failed = mutableListOf<Reminder>()
        for (reminder in liveReminders) {
            when (scheduleReminderUseCase.rearm(userId, reminder.id, timeZone)) {
                is AppResult.Success -> rearmed++
                is AppResult.Failure -> failed += reminder
            }
        }
        return RescheduleAllResult(rearmed = rearmed, failed = failed)
    }
}

data class RescheduleAllResult(
    val rearmed: Int,
    val failed: List<Reminder>,
)
