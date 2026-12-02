package com.stepwise.core.notifications

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import com.stepwise.core.model.ReminderOwnerKind

/**
 * `ARCHITECTURE.md` §18: "Notification channels split by category (Task reminders, Habit
 * reminders, Weekly Review ready, Insights/Recommendations) so a user can mute one category
 * without muting all." Only the first two are actually fired by anything today (DEV-027 scopes
 * Task/Habit reminders only, per `ADR-019`) - `WEEKLY_REVIEW_READY`/`INSIGHTS_RECOMMENDATIONS`
 * are declared now so a future task that builds either feature never needs its own channel-setup
 * code, matching this file's own one-time-registration shape, but nothing posts to them yet.
 */
object NotificationChannels {
    const val TASK_REMINDER = "task_reminder"
    const val HABIT_REMINDER = "habit_reminder"
    const val WEEKLY_REVIEW_READY = "weekly_review_ready"
    const val INSIGHTS_RECOMMENDATIONS = "insights_recommendations"

    /** Idempotent - `createNotificationChannel` on an already-existing channel id is a no-op. */
    fun registerAll(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        manager.createNotificationChannel(
            NotificationChannel(TASK_REMINDER, "Task reminders", NotificationManager.IMPORTANCE_DEFAULT),
        )
        manager.createNotificationChannel(
            NotificationChannel(HABIT_REMINDER, "Habit reminders", NotificationManager.IMPORTANCE_DEFAULT),
        )
        manager.createNotificationChannel(
            NotificationChannel(WEEKLY_REVIEW_READY, "Weekly Review ready", NotificationManager.IMPORTANCE_DEFAULT),
        )
        manager.createNotificationChannel(
            NotificationChannel(
                INSIGHTS_RECOMMENDATIONS,
                "Insights & recommendations",
                NotificationManager.IMPORTANCE_LOW,
            ),
        )
    }

    fun channelFor(ownerType: ReminderOwnerKind): String =
        when (ownerType) {
            ReminderOwnerKind.TASK -> TASK_REMINDER
            ReminderOwnerKind.HABIT -> HABIT_REMINDER
        }
}
