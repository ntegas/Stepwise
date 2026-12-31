package com.stepwise.app.phone

import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.os.VibrationEffect
import android.os.Vibrator
import androidx.compose.ui.graphics.toArgb
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.stepwise.app.Ended
import com.stepwise.app.R
import com.stepwise.app.RowRef
import com.stepwise.app.design.LightPalette
import com.stepwise.app.refOf
import com.stepwise.app.text.LineWords
import com.stepwise.app.text.Words
import com.stepwise.domain.engine.Line
import com.stepwise.domain.engine.LineKind
import com.stepwise.domain.engine.Signal
import com.stepwise.domain.engine.SignalKind
import com.stepwise.domain.engine.Signals
import com.stepwise.domain.engine.Tick
import com.stepwise.domain.engine.TimeSpent
import com.stepwise.domain.engine.Timers
import com.stepwise.domain.engine.seconds
import com.stepwise.domain.model.Data
import com.stepwise.domain.model.MarkState
import com.stepwise.domain.model.TimerRun
import kotlin.math.ceil
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

private const val REMIND = "remind"
private const val END = "end2"

/** A channel cannot be changed once it is made: this one had no vibration. */
private const val OLD_END = "end"
private const val QUIET = "quiet"
private const val ID = 1
private const val BUZZ = 400L
private const val PAUSE = 200L
private const val MINUTE = 60.0
private const val HOUR = 60

private val THREE_TIMES = longArrayOf(0, BUZZ, PAUSE, BUZZ, PAUSE, BUZZ)

/** The end of a timer while the app is open feels the same as the notification of a closed one. */
fun buzz(context: Context) {
    val vibrator = context.getSystemService(Vibrator::class.java) ?: return
    if (vibrator.hasVibrator()) vibrator.vibrate(VibrationEffect.createWaveform(THREE_TIMES, -1))
}

/** Shows and takes away notifications. One tag is one thing to tell, so a repeated wake never doubles it. */
class Notifier(
    private val context: Context,
) {
    private val manager = NotificationManagerCompat.from(context)

    /** What stands in the running notifications now, so they are posted again only when something changed. */
    private val shown = mutableMapOf<String, String>()

    fun channels(words: Words) {
        val sound = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).build()
        val end = NotificationChannel(END, words.get(R.string.channel_end), NotificationManager.IMPORTANCE_HIGH)
        end.setSound(RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION), sound)
        end.enableVibration(true)
        end.vibrationPattern = THREE_TIMES
        manager.deleteNotificationChannel(OLD_END)
        val high = NotificationManager.IMPORTANCE_HIGH
        val low = NotificationManager.IMPORTANCE_LOW
        manager.createNotificationChannels(
            listOf(
                NotificationChannel(REMIND, words.get(R.string.channel_remind), high),
                end,
                NotificationChannel(QUIET, words.get(R.string.channel_quiet), low),
            ),
        )
    }

    fun tell(
        signal: Signal,
        teller: Teller,
    ) {
        val words = teller.words
        val at = refOf(signal.root, signal.line, signal.day)
        val name = signal.line.item.title
        val open = Door.intent(context, Door.Open(at))
        when (signal.kind) {
            SignalKind.REMIND -> {
                val start = Signals.startOf(signal.line, signal.day, teller.zone)
                val under =
                    LineWords(
                        words,
                        teller.data,
                        teller.now,
                        teller.zone,
                    ).under(signal.line, day = signal.day, isStill = true).text
                val note = note(REMIND, remindTitle(words, name, start, teller.now), under, open)
                note.addAction(0, words.get(R.string.note_open), open)
                if (canMove(signal)) {
                    note.addAction(0, words.get(R.string.note_move), Door.intent(context, Door.Move(at)))
                }
                post(REMIND + at.lineId, note)
            }
            SignalKind.ASK -> {
                val time = checkNotNull(signal.line.time)
                val spent = words.duration(checkNotNull(time.seconds))
                val text = words.get(R.string.note_ask_text, words.slot(time), spent)
                val note = note(REMIND, words.get(R.string.note_ask, name), text, open)
                note.addAction(0, words.get(R.string.mark_done), act(Act.Mark(at, MarkState.DONE)))
                note.addAction(0, words.get(R.string.mark_partial), Door.intent(context, Door.Partly(at)))
                note.addAction(0, words.get(R.string.mark_todo), act(Act.Dismiss(at)))
                post(REMIND + at.lineId, note)
            }
            SignalKind.MARKED -> tellMarked(signal, teller)
        }
    }

    fun tellMarked(
        signal: Signal,
        teller: Teller,
    ) {
        val title = teller.words.get(R.string.note_marked, signal.line.item.title)
        saved(refOf(signal.root, signal.line, signal.day), signal.line, title, teller)
    }

    /** Nobody answered, so the timer has stopped by itself; the time can be corrected right from here. */
    fun tellStopped(
        run: TimerRun,
        name: String,
        teller: Teller,
    ) {
        val line = Tick.rootOf(teller.data, run)?.find(run.id) ?: return
        saved(refOf(run), line, teller.words.get(R.string.note_stopped, name), teller)
    }

    private fun saved(
        at: RowRef,
        line: Line,
        title: String,
        teller: Teller,
    ) {
        val spent = TimeSpent(teller.data).ofLine(line)
        val text = if (spent > 0) teller.words.get(R.string.note_marked_text, teller.words.duration(spent)) else ""
        val open = Door.intent(context, Door.Open(at))
        val note = note(QUIET, title, text, open)
        val fix = if (spent > 0) Door.intent(context, Door.Open(at, isTime = true)) else open
        note.addAction(0, teller.words.get(R.string.note_fix), fix)
        post(QUIET + at.lineId, note)
    }

    /** Only a deed of its own can go to another day. */
    private fun canMove(signal: Signal): Boolean =
        signal.root.id == signal.line.id && signal.line.kind in setOf(LineKind.DEED, LineKind.CIRCLE_DAY)

    private fun remindTitle(
        words: Words,
        name: String,
        start: Instant?,
        now: Instant,
    ): String {
        val left = start?.let { ceil((it - now).inWholeSeconds / MINUTE).toInt() } ?: return name
        return when (left) {
            0 -> words.get(R.string.note_starts, name)
            in 1 until HOUR -> words.count(R.plurals.note_in_minutes, left, name, left)
            HOUR -> words.get(R.string.note_in_hour, name)
            else -> name
        }
    }

    /** A countdown ended while the app was closed. */
    fun tellEnd(
        ended: Ended,
        teller: Teller,
    ) {
        val (data, words) = teller.data to teller.words
        val at = refOf(ended.run)
        val isMarked = data.mark(ended.run.itemId, ended.run.key)?.state == MarkState.DONE
        val target = words.duration(checkNotNull(ended.run.target))
        val title = words.get(if (isMarked) R.string.timer_ended else R.string.timer_over, ended.name)
        val text = if (isMarked) words.get(R.string.note_ended_text, target) else words.get(R.string.note_ended_open)
        val note = note(END, title, text, Door.intent(context, Door.Open(at)))
        note.setCategory(NotificationCompat.CATEGORY_ALARM).setSilent(!data.settings.timerSound)
        post(END + at.lineId, note)
    }

    /** Every running timer has its own line; after three hours it asks instead. */
    fun showRuns(teller: Teller) {
        val (data, words) = teller.data to teller.words
        val now = teller.now
        val wanted =
            data.runs.values
                .filter { it.itemId in data.items }
                .associateBy { "run" + it.id }
        activeTags().filter { it.startsWith("run") && it !in wanted }.forEach(::cancel)
        for ((tag, run) in wanted) {
            val isAsking = Timers.asksAt(run)?.let { it <= now } == true
            val state = "$run $isAsking ${words.locale} ${data.items[run.itemId]?.title}"
            if (shown[tag] == state) continue
            // A question has to be heard even when the quiet line is already there.
            if (isAsking) cancel(tag)
            val isPosted = post(tag, if (isAsking) question(data, run, now, words) else running(data, run, now, words))
            if (isPosted) shown[tag] = state
        }
    }

    private fun running(
        data: Data,
        run: TimerRun,
        now: Instant,
        words: Words,
    ): NotificationCompat.Builder {
        val name = data.items.getValue(run.itemId).title
        val isOn = run.runningSince != null
        val end = Timers.endsAt(run)
        val title = words.get(if (isOn) R.string.note_runs else R.string.note_paused, name)
        val left = run.target?.minus(run.elapsed(now))?.coerceAtLeast(0)
        val text = if (isOn) "" else words.clock(left ?: run.elapsed(now))
        val note = note(QUIET, title, text, Door.intent(context, Door.Run(refOf(run))))
        note
            .setOngoing(true)
            .setAutoCancel(false)
            .setOnlyAlertOnce(true)
            .setTimeoutAfter(0)
        note.setCategory(NotificationCompat.CATEGORY_STOPWATCH).setShowWhen(isOn).setUsesChronometer(isOn)
        note.setChronometerCountDown(end != null)
        note.setWhen((end ?: (now - run.elapsed(now).seconds)).toEpochMilliseconds())
        val turn = words.get(if (isOn) R.string.pause else R.string.resume)
        note.addAction(0, turn, act(Act.Timer(run.id, isOn = !isOn)))
        note.addAction(0, words.get(R.string.finish), act(Act.Finish(run.id)))
        return note
    }

    private fun question(
        data: Data,
        run: TimerRun,
        now: Instant,
        words: Words,
    ): NotificationCompat.Builder {
        val name = data.items.getValue(run.itemId).title
        val gone = words.duration(run.elapsed(now) / HOUR * HOUR)
        val open = Door.intent(context, Door.Run(refOf(run)))
        val note = note(REMIND, words.get(R.string.note_long, name, gone), words.get(R.string.note_long_text), open)
        note.setOngoing(true).setAutoCancel(false).setTimeoutAfter(0)
        note.addAction(0, words.get(R.string.note_yes), act(Act.Confirm(run.id)))
        note.addAction(0, words.get(R.string.note_stop), act(Act.Finish(run.id)))
        return note
    }

    /** Takes away what was answered, moved or deleted meanwhile, wherever that was done. */
    fun keepOnly(lineIds: Set<String>) =
        activeTags().filter { it.startsWith(REMIND) && it.removePrefix(REMIND) !in lineIds }.forEach(::cancel)

    fun dismiss(at: RowRef) = cancel(REMIND + at.lineId)

    private fun note(
        channel: String,
        title: String,
        text: String,
        open: PendingIntent,
    ) = NotificationCompat
        .Builder(context, channel)
        .setSmallIcon(R.drawable.ic_note)
        .setColor(LightPalette.accent.toArgb())
        .setContentTitle(title)
        .setContentText(text)
        .setStyle(NotificationCompat.BigTextStyle().bigText(text))
        .setContentIntent(open)
        .setAutoCancel(true)
        // The names of deeds are private: a locked phone shows them only if its owner allows it.
        .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
        .setTimeoutAfter(DAY.inWholeMilliseconds)

    private fun act(act: Act): PendingIntent = ActReceiver.intent(context, act)

    private fun activeTags(): List<String> = manager.activeNotifications.mapNotNull { it.tag }

    private fun cancel(tag: String) {
        shown -= tag
        manager.cancel(tag, ID)
    }

    @SuppressLint("MissingPermission") // Checked right here; without the permission nothing is shown.
    private fun post(
        tag: String,
        note: NotificationCompat.Builder,
    ): Boolean {
        val isAllowed = manager.areNotificationsEnabled()
        if (isAllowed) manager.notify(tag, ID, note.build())
        return isAllowed
    }

    private companion object {
        val DAY = 24.hours
    }
}
