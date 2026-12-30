package com.stepwise.app.phone

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.text.format.DateFormat
import androidx.core.content.edit
import com.stepwise.app.AppModel
import com.stepwise.app.RowRef
import com.stepwise.app.text.Words
import com.stepwise.app.ui.localized
import com.stepwise.domain.engine.Signals
import com.stepwise.domain.model.Data
import com.stepwise.domain.model.Settings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlin.time.Clock
import kotlin.time.Duration.Companion.hours
import kotlin.time.Instant

/**
 * Everything of the app that lives outside of its pages: alarms, notifications and the widget. There is one alarm,
 * for the nearest moment at which something happens; it is set again after every change of the data.
 */
class Phone(
    private val context: Context,
    private val model: AppModel,
    private val clock: () -> Instant = { Clock.System.now() },
    /** Draws the widget again. */
    private val onChange: suspend () -> Unit = {},
) {
    private val notifier = Notifier(context)
    private val kept = context.getSharedPreferences("phone", Context.MODE_PRIVATE)
    private val lock = Mutex()

    fun start(scope: CoroutineScope) {
        scope.launch {
            wake()
            model.data.filterNotNull().collectLatest { refresh() }
        }
    }

    /** Carries out what time has brought, tells about it and sets the next alarm. */
    suspend fun wake() {
        val ended = model.wake()
        lock.withLock {
            val data = model.data.value ?: return@withLock
            val now = clock()
            val words = wordsOf(context, data.settings)
            notifier.channels(words)
            // Nothing is told twice, and after a long time switched off only the last hours still matter.
            val told = Instant.fromEpochMilliseconds(kept.getLong(TOLD, now.toEpochMilliseconds()))
            val since = maxOf(minOf(told, now), now - LATE)
            if (!model.isOnScreen) ended.forEach { notifier.tellEnd(it, data, words) }
            if (data.settings.remind) {
                Signals(data, model.zone()).between(since, now).forEach {
                    notifier.tell(it, now, data, words, model.zone())
                }
            }
            kept.edit { putLong(TOLD, now.toEpochMilliseconds()) }
        }
        refresh()
    }

    private suspend fun refresh() {
        lock.withLock {
            val data = model.data.value ?: return@withLock
            val now = clock()
            notifier.clearAnswered(data)
            notifier.showRuns(data, now, wordsOf(context, data.settings))
            setAlarm(data, now)
        }
        onChange()
    }

    private fun setAlarm(
        data: Data,
        now: Instant,
    ) {
        val alarms = context.getSystemService(AlarmManager::class.java)
        val at = Signals(data, model.zone()).next(now).toEpochMilliseconds()
        val intent = Intent(context, WakeReceiver::class.java)
        val pending =
            PendingIntent.getBroadcast(
                context,
                0,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S || alarms.canScheduleExactAlarms()) {
            alarms.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pending)
        } else {
            alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pending)
        }
    }

    suspend fun carryOut(act: Act) {
        val actions = model.actions
        when (act) {
            is Act.Mark -> actions.set(act.at, act.state)
            is Act.Dismiss -> notifier.dismiss(act.at)
            is Act.Start -> actions.startTimer(act.at)
            is Act.Timer -> actions.setRun(act.runId, act.isOn)
            is Act.Finish -> actions.finish(act.runId)
            is Act.Confirm -> actions.confirm(act.runId)
        }
        if (act is Act.Mark) notifier.dismiss(act.at)
        model.settled()
        refresh()
    }

    fun dismiss(at: RowRef) = notifier.dismiss(at)

    private companion object {
        const val TOLD = "told"
        val LATE = 12.hours
    }
}

/** The words of the chosen language for places without a page. */
fun wordsOf(
    context: Context,
    settings: Settings,
): Words {
    val own = localized(context, context.resources.configuration, settings.language)
    return Words(own.resources, settings, DateFormat.is24HourFormat(context))
}
