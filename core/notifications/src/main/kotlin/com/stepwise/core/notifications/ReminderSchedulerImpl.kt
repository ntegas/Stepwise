package com.stepwise.core.notifications

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.workDataOf
import com.stepwise.core.common.Clock
import com.stepwise.core.model.Reminder
import com.stepwise.core.model.ReminderId
import com.stepwise.domain.repository.ReminderScheduler
import java.util.concurrent.TimeUnit
import kotlin.time.Instant

/**
 * `:domain`'s sole [ReminderScheduler] implementation (`ARCHITECTURE.md` §18, `ADR-019`,
 * DEV-027). Exact alarm (`AlarmManager.setExactAndAllowWhileIdle`) when `SCHEDULE_EXACT_ALARM`
 * special access is currently granted; an inexact [WorkManager] one-time request otherwise,
 * since that special access is user-revocable at any time and reminders firing late is a far
 * better failure mode than reminders silently never firing at all. Both paths are tagged with
 * the reminder's own id so [cancel] can drop whichever one is actually live without needing to
 * remember which path [schedule] originally chose.
 *
 * Plain constructor, not `@Inject` - [ReminderScheduler] is an interface Hilt resolves via an
 * explicit `@Provides` in `:app`'s DI graph, the same convention every other `*RepositoryImpl`
 * in this codebase already follows (`ActivityRepositoryImpl`/`HabitRepositoryImpl`, DEV-012/013),
 * rather than `@Binds` on an `@Inject`-constructed impl.
 */
class ReminderSchedulerImpl(
    private val context: Context,
    private val workManager: WorkManager,
    private val clock: Clock,
) : ReminderScheduler {
    override suspend fun schedule(
        reminder: Reminder,
        firesAt: Instant,
    ) {
        cancel(reminder.id)
        if (canScheduleExactAlarms()) {
            scheduleExactAlarm(reminder, firesAt)
        } else {
            scheduleWorkManagerFallback(reminder, firesAt)
        }
    }

    override suspend fun cancel(reminderId: ReminderId) {
        val alarmManager = context.getSystemService(AlarmManager::class.java)
        alarmManager?.cancel(alarmPendingIntent(reminderId))
        workManager.cancelUniqueWork(workName(reminderId))
    }

    private fun canScheduleExactAlarms(): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return true
        val alarmManager = context.getSystemService(AlarmManager::class.java)
        return alarmManager?.canScheduleExactAlarms() ?: false
    }

    private fun scheduleExactAlarm(
        reminder: Reminder,
        firesAt: Instant,
    ) {
        val alarmManager = context.getSystemService(AlarmManager::class.java) ?: return
        alarmManager.setExactAndAllowWhileIdle(
            AlarmManager.RTC_WAKEUP,
            firesAt.toEpochMilliseconds(),
            alarmPendingIntent(reminder.id),
        )
    }

    private fun scheduleWorkManagerFallback(
        reminder: Reminder,
        firesAt: Instant,
    ) {
        val delayMillis = (firesAt.toEpochMilliseconds() - clock.now().toEpochMilliseconds()).coerceAtLeast(0)
        val request =
            OneTimeWorkRequestBuilder<ReminderWorker>()
                .setInitialDelay(delayMillis, TimeUnit.MILLISECONDS)
                .setInputData(workDataOf(ReminderWorker.KEY_REMINDER_ID to reminder.id.value))
                .build()
        workManager.enqueueUniqueWork(workName(reminder.id), ExistingWorkPolicy.REPLACE, request)
    }

    private fun alarmPendingIntent(reminderId: ReminderId): PendingIntent {
        val intent =
            Intent(context, ReminderAlarmReceiver::class.java)
                .putExtra(ReminderAlarmReceiver.EXTRA_REMINDER_ID, reminderId.value)
        return PendingIntent.getBroadcast(
            context,
            reminderId.value.hashCode(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    private fun workName(reminderId: ReminderId): String = "reminder-${reminderId.value}"
}
