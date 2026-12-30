package com.stepwise.app.phone

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.text.format.DateFormat
import androidx.core.content.edit
import com.stepwise.app.AppModel
import com.stepwise.app.News
import com.stepwise.app.RowRef
import com.stepwise.app.text.Words
import com.stepwise.app.ui.localized
import com.stepwise.domain.engine.Signals
import com.stepwise.domain.model.Data
import com.stepwise.domain.model.Settings
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.datetime.TimeZone
import kotlin.time.Clock
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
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

    /** The data as it was told about last: what was due before a change is told before the change hides it. */
    private var seen: Data? = null

    fun start(scope: CoroutineScope) {
        scope.launch {
            wake()
            model.data.filterNotNull().collectLatest { refresh() }
        }
    }

    /** Carries out what time has brought, tells about it and sets the next alarm. */
    suspend fun wake() {
        model.wake()
        refresh()
    }

    @Suppress("TooGenericExceptionCaught") // Without the next alarm the app would stay silent for good.
    private suspend fun refresh() {
        lock.withLock {
            val now = clock()
            try {
                val data = checkNotNull(model.data.value)
                tell(data, now)
                setAlarm(Signals(data, model.zone()).next(now))
            } catch (stop: CancellationException) {
                throw stop
            } catch (_: Exception) {
                setAlarm(now + RETRY)
            }
        }
        onChange()
    }

    private fun tell(
        data: Data,
        now: Instant,
    ) {
        val words = wordsOf(context, data.settings)
        val teller = Teller(data, now, words, model.zone())
        notifier.channels(words)
        // Nothing is told twice, and after a long time switched off only the last hours still matter.
        val told = Instant.fromEpochMilliseconds(kept.getLong(TOLD, now.toEpochMilliseconds()))
        val since = maxOf(minOf(told, now), now - LATE)
        val waiting = Signals(data, model.zone()).between(now - DAY, now).associateBy { it.kind to it.line.id }
        if (data.settings.remind) {
            Signals(seen ?: data, model.zone())
                .between(since, now)
                .mapNotNull { waiting[it.kind to it.line.id] }
                .forEach { notifier.tell(it, teller) }
        }
        for (news in model.takeNews()) {
            when (news) {
                is News.CountdownOver -> if (news.ended.isPast) notifier.tellEnd(news.ended, teller)
                is News.TimerStopped -> notifier.tellStopped(news.run, news.name, teller)
                is News.Marked -> if (data.settings.remind) notifier.tellMarked(news.signal, teller)
            }
        }
        seen = data
        kept.edit { putLong(TOLD, now.toEpochMilliseconds()) }
        notifier.keepOnly(if (data.settings.remind) waiting.values.map { it.line.id }.toSet() else emptySet())
        notifier.showRuns(teller)
    }

    private fun setAlarm(moment: Instant) {
        val alarms = context.getSystemService(AlarmManager::class.java)
        val at = moment.toEpochMilliseconds()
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
        model.settled()
        refresh()
    }

    fun dismiss(at: RowRef) = notifier.dismiss(at)

    private companion object {
        const val TOLD = "told"
        val LATE = 12.hours
        val DAY = 24.hours
        val RETRY = 15.minutes
    }
}

/** What is needed to put anything into words. */
class Teller(
    val data: Data,
    val now: Instant,
    val words: Words,
    val zone: TimeZone,
)

/** The words of the chosen language for places without a page. */
fun wordsOf(
    context: Context,
    settings: Settings,
): Words {
    val own = localized(context, context.resources.configuration, settings.language)
    return Words(own.resources, settings, DateFormat.is24HourFormat(context))
}
