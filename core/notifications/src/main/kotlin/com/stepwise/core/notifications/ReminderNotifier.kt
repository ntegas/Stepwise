package com.stepwise.core.notifications

import android.Manifest
import android.app.PendingIntent
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.ActivityCompat
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.stepwise.core.common.AppResult
import com.stepwise.core.model.HabitId
import com.stepwise.core.model.ReminderId
import com.stepwise.core.model.ReminderOwnerKind
import com.stepwise.core.model.TaskId
import com.stepwise.domain.repository.AuthRepository
import com.stepwise.domain.repository.HabitRepository
import com.stepwise.domain.repository.ReminderRepository
import com.stepwise.domain.repository.TaskRepository
import com.stepwise.domain.usecase.GetSettingsUseCase
import com.stepwise.domain.usecase.ScheduleReminderUseCase
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.first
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
    @Suppress("LongParameterList") // One repository/Use Case per thing a fired reminder needs to check or act on.
    constructor(
        @ApplicationContext private val context: Context,
        private val reminderRepository: ReminderRepository,
        private val taskRepository: TaskRepository,
        private val habitRepository: HabitRepository,
        private val scheduleReminderUseCase: ScheduleReminderUseCase,
        private val authRepository: AuthRepository,
        private val getSettingsUseCase: GetSettingsUseCase,
    ) {
        // DEV-027 review panel, HIGH: re-verifies the fired Reminder's own userId against
        // whoever is CURRENTLY signed in, not just the row's own stored field - AlarmManager/
        // WorkManager entries are OS-level state with no tie to session lifecycle, and the local
        // Room DB is one shared, un-scoped file for the whole device. Without this, a reminder
        // armed under one account that is still pending when a different account signs in on
        // the same device (e.g. after a future Sign Out that keeps the local cache) would post
        // a notification revealing the first account's Task/Habit title to whoever is now
        // signed in. Failing closed (no post, no rearm) on any mismatch - including nobody
        // signed in - costs nothing on the overwhelmingly common single-account-per-device path.
        suspend fun notifyAndRollForward(reminderId: ReminderId) {
            val reminder =
                (reminderRepository.getById(reminderId) as? AppResult.Success)?.value
                    ?: return
            val currentUserId = authRepository.observeUserId().first()
            if (reminder.sync.isDeleted || reminder.userId != currentUserId) return
            // DEV-030 review fix: Settings.notificationsEnabled (/PRODUCT_CANON.md §58) is a
            // master mute switch, not a per-reminder cancellation - a muted reminder still rolls
            // forward to its next occurrence below, so turning notifications back on later picks
            // up future reminders without the user needing to recreate anything.
            val notificationsEnabled =
                (getSettingsUseCase.execute(currentUserId) as? AppResult.Success)?.value?.notificationsEnabled != false
            if (notificationsEnabled) {
                postNotification(reminderId, reminder.ownerType, titleFor(reminder.ownerType, reminder.ownerId))
            }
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

        // Tap destination (DEV-027 review panel): opens the app's own launcher activity, not a
        // specific Task/Habit Detail screen - no canonical doc names which screen a tapped
        // reminder notification should land on, and :core:notifications must not depend on
        // :app to reference MainActivity directly (the dependency points the other way). Using
        // the package's own launcher Intent (PackageManager.getLaunchIntentForPackage) avoids
        // that edge entirely while still turning "tap does nothing" into "tap opens the app" -
        // which screen is left open as VERIFICATION DEBT, not invented here.
        // The permission check is inlined (not a separate hasNotificationPermission() helper)
        // because Android Lint's MissingPermission detector only recognizes this exact
        // checkSelfPermission(...) == PERMISSION_GRANTED guard shape in the SAME method as the
        // call it protects - a boolean extracted into its own function is invisible to it.
        private fun postNotification(
            reminderId: ReminderId,
            ownerType: ReminderOwnerKind,
            title: String,
        ) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                ActivityCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
                PackageManager.PERMISSION_GRANTED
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
                    .setContentIntent(launchAppPendingIntent(reminderId))
                    .build()
            NotificationManagerCompat.from(context).notify(reminderId.value.hashCode(), notification)
        }

        private fun launchAppPendingIntent(reminderId: ReminderId): PendingIntent? {
            val launchIntent = context.packageManager.getLaunchIntentForPackage(context.packageName) ?: return null
            return PendingIntent.getActivity(
                context,
                reminderId.value.hashCode(),
                launchIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
        }
    }
