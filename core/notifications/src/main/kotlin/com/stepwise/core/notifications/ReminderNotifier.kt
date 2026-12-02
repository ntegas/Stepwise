package com.stepwise.core.notifications

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.stepwise.core.common.AppResult
import com.stepwise.core.model.HabitId
import com.stepwise.core.model.ReminderId
import com.stepwise.core.model.ReminderOwnerKind
import com.stepwise.core.model.TaskId
import com.stepwise.domain.repository.HabitRepository
import com.stepwise.domain.repository.ReminderRepository
import com.stepwise.domain.repository.TaskRepository
import com.stepwise.domain.usecase.ScheduleReminderUseCase
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.datetime.TimeZone
import javax.inject.Inject

/**
 * The one place a fired reminder actually becomes a visible notification AND rolls a recurring
 * reminder forward to its next occurrence (`ADR-019` point 4) - both [ReminderAlarmReceiver]
 * (the exact-alarm path) and [ReminderWorker] (the `WorkManager` fallback path) call this
 * instead of each duplicating "look the Reminder up, build a notification, call
 * [ScheduleReminderUseCase.rearm]."
 */
class ReminderNotifier
    @Inject
    constructor(
        @ApplicationContext private val context: Context,
        private val reminderRepository: ReminderRepository,
        private val taskRepository: TaskRepository,
        private val habitRepository: HabitRepository,
        private val scheduleReminderUseCase: ScheduleReminderUseCase,
    ) {
        suspend fun notifyAndRollForward(reminderId: ReminderId) {
            val reminder =
                (reminderRepository.getById(reminderId) as? AppResult.Success)?.value
                    ?: return
            if (reminder.sync.isDeleted) return
            postNotification(reminderId, reminder.ownerType, titleFor(reminder.ownerType, reminder.ownerId))
            // A one-off owner whose anchor has already passed correctly fails here and does not
            // re-arm - a reminder fires once unless its owner is recurring (ADR-019 point 4).
            scheduleReminderUseCase.rearm(reminder.userId, reminder.id, TimeZone.currentSystemDefault())
        }

        private suspend fun titleFor(
            ownerType: ReminderOwnerKind,
            ownerId: String,
        ): String =
            when (ownerType) {
                ReminderOwnerKind.TASK ->
                    (taskRepository.getById(TaskId(ownerId)) as? AppResult.Success)?.value?.title
                ReminderOwnerKind.HABIT ->
                    (habitRepository.getById(HabitId(ownerId)) as? AppResult.Success)?.value?.title
            } ?: context.getString(R.string.reminder_notification_fallback_title)

        // No setContentIntent/tap destination yet - no canonical doc names which screen a tapped
        // reminder notification should open (Task/Habit Detail doesn't exist as a destination
        // for every entry point today). Disclosed as VERIFICATION DEBT rather than inventing one.
        // The permission check is inlined (not a separate hasNotificationPermission() helper)
        // because Android Lint's MissingPermission detector only recognizes this exact
        // checkSelfPermission(...) == PERMISSION_GRANTED guard shape in the SAME method as the
        // call it protects - a boolean extracted into its own function is invisible to it.
        private fun postNotification(
            reminderId: ReminderId,
            ownerType: ReminderOwnerKind,
            title: String,
        ) {
            val permission = Manifest.permission.POST_NOTIFICATIONS
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                ContextCompat.checkSelfPermission(context, permission) != PackageManager.PERMISSION_GRANTED
            ) {
                return
            }
            val notification =
                NotificationCompat
                    .Builder(context, NotificationChannels.channelFor(ownerType))
                    .setSmallIcon(android.R.drawable.ic_popup_reminder)
                    .setContentTitle(title)
                    .setContentText(context.getString(R.string.reminder_notification_text))
                    .setPriority(NotificationCompat.PRIORITY_DEFAULT)
                    .setAutoCancel(true)
                    .build()
            NotificationManagerCompat.from(context).notify(reminderId.value.hashCode(), notification)
        }
    }
