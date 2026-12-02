package com.stepwise.core.notifications

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.stepwise.core.model.ReminderId
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * `AlarmManager`'s own exact-alarm fire target (`ReminderSchedulerImpl.scheduleExactAlarm`).
 * `@AndroidEntryPoint` gives Hilt field injection on a `BroadcastReceiver`, the same mechanism
 * it already uses for this codebase's Activities - `BroadcastReceiver.onReceive` is not itself
 * `suspend`, so the real work is launched on a short-lived scope rather than blocking the main
 * thread, the standard pattern for a receiver that needs to do async work (per Android's own
 * guidance: unlike a `WorkManager` job, a plain receiver is not guaranteed extra time beyond
 * `onReceive` returning, so this is best-effort completion, not a guaranteed one - acceptable
 * here since the worst case is one missed notification, not data loss; [ReminderWorker] below is
 * the path that *is* guaranteed to finish, used specifically when exact-alarm access isn't
 * granted).
 */
@AndroidEntryPoint
class ReminderAlarmReceiver : BroadcastReceiver() {
    @Inject
    lateinit var notifier: ReminderNotifier

    override fun onReceive(
        context: Context,
        intent: Intent,
    ) {
        val reminderId = intent.getStringExtra(EXTRA_REMINDER_ID) ?: return
        CoroutineScope(SupervisorJob() + Dispatchers.Default).launch {
            notifier.notifyAndRollForward(ReminderId(reminderId))
        }
    }

    companion object {
        const val EXTRA_REMINDER_ID = "reminder_id"
    }
}

/**
 * The `WorkManager` fallback path's own worker (`ReminderSchedulerImpl.scheduleWorkManagerFallback`)
 * - a real [CoroutineWorker] `WorkManager` guarantees gets to actually finish, not a best-effort
 * receiver launch like [ReminderAlarmReceiver] above. `@HiltWorker`/`@AssistedInject` is the
 * standard `androidx.hilt.work` pattern for constructor-injecting a dependency ([ReminderNotifier])
 * alongside the two framework-supplied `@Assisted` parameters `WorkManager` itself provides -
 * requires the app's own `Configuration.Provider` (`:app`, DI wiring) to actually register the
 * `HiltWorkerFactory` this annotation generates, or `WorkManager` falls back to its default
 * reflection-based factory and fails to construct this worker at all.
 */
@HiltWorker
class ReminderWorker
    @AssistedInject
    constructor(
        @Assisted context: Context,
        @Assisted params: WorkerParameters,
        private val notifier: ReminderNotifier,
    ) : CoroutineWorker(context, params) {
        override suspend fun doWork(): Result {
            val reminderId = inputData.getString(KEY_REMINDER_ID) ?: return Result.failure()
            notifier.notifyAndRollForward(ReminderId(reminderId))
            return Result.success()
        }

        companion object {
            const val KEY_REMINDER_ID = "reminder_id"
        }
    }
