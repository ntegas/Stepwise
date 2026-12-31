package com.stepwise.app

import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.stepwise.app.phone.Act
import com.stepwise.app.phone.ActReceiver
import com.stepwise.app.phone.Door
import com.stepwise.app.phone.DoorActivity
import com.stepwise.app.phone.Phone
import com.stepwise.app.phone.WakeReceiver
import com.stepwise.data.Store
import com.stepwise.domain.engine.plusDays
import com.stepwise.domain.model.Item
import com.stepwise.domain.model.ItemKind
import com.stepwise.domain.model.Keys
import com.stepwise.domain.model.ListShow
import com.stepwise.domain.model.Mark
import com.stepwise.domain.model.MarkState
import com.stepwise.domain.model.Pulse
import com.stepwise.domain.model.Record
import com.stepwise.domain.model.Remind
import com.stepwise.domain.model.Schedule
import com.stepwise.domain.model.Settings
import com.stepwise.domain.model.TimeSlot
import com.stepwise.domain.model.TimerSpec
import com.stepwise.domain.model.put
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.datetime.LocalTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

/** The app as the phone sees it while it is closed: alarms, notifications and their buttons. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "ru", application = android.app.Application::class)
class PhoneTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val notes = shadowOf(context.getSystemService(NotificationManager::class.java))
    private val alarms = shadowOf(context.getSystemService(AlarmManager::class.java))
    private var now: Instant = Sample.at(12, 0)
    private lateinit var model: AppModel
    private lateinit var phone: Phone

    private val today = Sample.today
    private val data get() = checkNotNull(model.data.value)

    private fun begin(vararg records: Record) =
        runBlocking {
            val store = Store.open(context)
            store.update { (listOf(Settings(welcomed = true), Pulse(now)) + records).map(::put) }
            model = AppModel(store, CoroutineScope(Dispatchers.Unconfined), { now }, { Sample.zone })
            phone = Phone(context, model, { now })
            phone.wake()
        }

    private fun wakeAt(at: Instant) {
        now = at
        runBlocking { phone.wake() }
    }

    private fun title(note: Notification) = note.extras.getCharSequence(Notification.EXTRA_TITLE).toString()

    private fun text(note: Notification) = note.extras.getCharSequence(Notification.EXTRA_TEXT).toString()

    private fun titles() = notes.allNotifications.map(::title)

    private fun buttons(note: Notification) = note.actions.map { it.title.toString() }

    private fun alarmAt(): Long = checkNotNull(alarms.scheduledAlarms.minByOrNull { it.triggerAtMs }).triggerAtMs

    private fun boxing(
        autoMark: Boolean = false,
        remind: Remind? = Remind.Before(30),
    ) = Item(
        "box",
        "Бокс",
        today,
        schedule =
            Schedule(
                today,
                time = TimeSlot(LocalTime(19, 0), LocalTime(20, 0), autoMark),
                remind = remind,
            ),
    )

    @Test
    fun remindsOnceAndSetsTheNextAlarm() {
        begin(boxing())
        assertEquals(Sample.at(18, 30).toEpochMilliseconds(), alarmAt())
        wakeAt(Sample.at(18, 30))
        val note = notes.allNotifications.single()
        assertEquals("Бокс через 30 минут", title(note))
        assertEquals("19:00–20:00", text(note))
        assertEquals(listOf("Открыть", "Перенести"), buttons(note))
        assertEquals(Sample.at(20, 0).toEpochMilliseconds(), alarmAt())
        context.getSystemService(NotificationManager::class.java).cancelAll()
        wakeAt(Sample.at(18, 31))
        assertTrue(titles().isEmpty())
    }

    @Test
    fun asksWhenTheTimeIsOverAndTakesTheAnswer() {
        begin(boxing(remind = null))
        wakeAt(Sample.at(20, 0))
        val note = notes.allNotifications.single()
        assertEquals("Бокс: сделано?", title(note))
        assertEquals("Время 19:00–20:00 вышло. Запишется 1 ч", text(note))
        assertEquals(listOf("Сделано", "Частично", "Не сделано"), buttons(note))
        val at = RowRef("box", Keys.ONCE, Mark.idOf("box", Keys.ONCE), today)
        runBlocking { phone.carryOut(Act.Mark(at, MarkState.DONE)) }
        // An old button tapped again changes nothing.
        runBlocking { phone.carryOut(Act.Mark(at, MarkState.DONE)) }
        assertEquals(MarkState.DONE, data.mark("box", Keys.ONCE)?.state)
        assertEquals(3600L, data.entries.values.sumOf { it.seconds })
        assertTrue(titles().isEmpty())
    }

    @Test
    fun tellsAboutADeedThatMarkedItself() {
        begin(boxing(autoMark = true, remind = null))
        wakeAt(Sample.at(20, 0))
        val note = notes.allNotifications.single()
        assertEquals("Бокс: отмечено", title(note))
        assertEquals("Записано 1 ч", text(note))
        assertEquals(listOf("Исправить"), buttons(note))
    }

    @Test
    fun endOfATimerVibrates() {
        begin()
        val channels = context.getSystemService(NotificationManager::class.java).notificationChannels
        assertTrue(channels.single { it.id == "end2" }.shouldVibrate())
        assertTrue(channels.none { it.id == "end" })
    }

    @Test
    fun staysSilentWhenRemindersAreOff() {
        begin(boxing(), Settings(welcomed = true, remind = false))
        wakeAt(Sample.at(18, 30))
        wakeAt(Sample.at(20, 0))
        assertTrue(titles().isEmpty())
    }

    @Test
    fun aDeedDoneInTheAppIsNotAskedAboutAnyMore() {
        begin(boxing(remind = null))
        wakeAt(Sample.at(20, 0))
        model.actions.tap(RowRef("box", Keys.ONCE, Mark.idOf("box", Keys.ONCE), today))
        runBlocking { model.settled() }
        wakeAt(Sample.at(20, 1))
        assertTrue(titles().isEmpty())
    }

    @Test
    fun showsARunningTimerAndItsEnd() {
        begin(Item("plank", "Планка", today, schedule = Schedule(today), timer = TimerSpec.Down(40)))
        val at = RowRef("plank", Keys.ONCE, Mark.idOf("plank", Keys.ONCE), today)
        runBlocking {
            phone.carryOut(Act.Start(at))
            phone.carryOut(Act.Start(at))
        }
        val note = notes.allNotifications.single()
        assertEquals("Идёт: Планка", title(note))
        assertEquals(listOf("Пауза", "Закончить"), buttons(note))
        assertTrue(note.extras.getBoolean(Notification.EXTRA_CHRONOMETER_COUNT_DOWN))
        assertEquals((now + 40.seconds).toEpochMilliseconds(), alarmAt())
        wakeAt(now + 40.seconds)
        assertEquals("Планка: сделано", title(notes.allNotifications.single()))
        assertEquals("Отмечено, записано 40 сек", text(notes.allNotifications.single()))
        assertEquals(MarkState.DONE, data.mark("plank", Keys.ONCE)?.state)
    }

    @Test
    fun asksAboutALongTimerAndStopsItWithoutAnAnswer() {
        begin(Item("work", "Работа", today, schedule = Schedule(today), timer = TimerSpec.Up))
        val id = Mark.idOf("work", Keys.ONCE)
        runBlocking { phone.carryOut(Act.Start(RowRef("work", Keys.ONCE, id, today))) }
        val start = now
        wakeAt(start + 3.hours)
        val note = notes.allNotifications.single()
        assertEquals("Работа: таймер идёт уже 3 ч", title(note))
        assertEquals(listOf("Да, идёт", "Остановить"), buttons(note))
        runBlocking { phone.carryOut(Act.Confirm(id)) }
        assertEquals(listOf("Идёт: Работа"), titles())
        wakeAt(start + 6.hours)
        wakeAt(start + 7.hours + 10.minutes)
        assertTrue(data.runs.isEmpty())
        assertEquals(7 * 3600L, data.entries.values.sumOf { it.seconds })
        val stopped = notes.allNotifications.single()
        assertEquals("Работа: таймер остановлен", title(stopped))
        assertEquals("Записано 7 ч", text(stopped))
    }

    @Test
    fun aPauseFromAnOldButtonIsNotTurnedAround() {
        begin(Item("work", "Работа", today, schedule = Schedule(today), timer = TimerSpec.Up))
        val id = Mark.idOf("work", Keys.ONCE)
        runBlocking {
            phone.carryOut(Act.Start(RowRef("work", Keys.ONCE, id, today)))
            phone.carryOut(Act.Timer(id, isOn = false))
            phone.carryOut(Act.Timer(id, isOn = false))
        }
        assertNull(data.runs.getValue(id).runningSince)
        assertEquals(listOf("На паузе: Работа"), titles())
    }

    @Test
    fun aDayWithThePhoneSwitchedOffDoesNotPourOutOldQuestions() {
        begin(boxing(), Item("a", "Врач", today, schedule = Schedule(today, remind = Remind.At(LocalTime(13, 0)))))
        wakeAt(Sample.at(12, 0, today.plusDays(2)))
        assertTrue(titles().isEmpty())
    }

    @Test
    fun aReminderThatWasDueBeforeTheDeedExistedIsNotTold() {
        begin()
        now = Sample.at(18, 45)
        model.actions.save(listOf(boxing()))
        runBlocking { model.settled() }
        wakeAt(Sample.at(18, 46))
        assertTrue(titles().isEmpty())
        assertEquals(Sample.at(20, 0).toEpochMilliseconds(), alarmAt())
    }

    @Test
    fun aMovedDeedTakesItsReminderAway() {
        begin(boxing())
        wakeAt(Sample.at(18, 30))
        assertEquals(1, titles().size)
        model.actions.move(RowRef("box", Keys.ONCE, "box|once", today), today.plusDays(1))
        runBlocking { model.settled() }
        wakeAt(Sample.at(18, 31))
        assertTrue(titles().isEmpty())
    }

    @Test
    fun aLineOfAListIsAnsweredTheNextMorning() {
        val list = Item("home", "Дом", today, ItemKind.LIST, show = ListShow.All)
        begin(list, boxing(remind = null).copy(parentId = "home"))
        wakeAt(Sample.at(20, 0))
        assertEquals(listOf("Бокс: сделано?"), titles())
        val at = RowRef("home", today.toString(), "box|once", today)
        now = Sample.at(8, 0, today.plusDays(1))
        runBlocking { phone.carryOut(Act.Mark(at, MarkState.DONE)) }
        assertEquals(today, data.mark("box", Keys.ONCE)?.day)
        assertTrue(titles().isEmpty())
    }

    @Test
    fun whenTheCountdownEndsOnScreenThePhoneStaysSilent() {
        begin(Item("plank", "Планка", today, schedule = Schedule(today), timer = TimerSpec.Down(40)))
        model.isOnScreen = true
        runBlocking { phone.carryOut(Act.Start(RowRef("plank", Keys.ONCE, "plank|once", today))) }
        wakeAt(now + 40.seconds)
        assertTrue(titles().isEmpty())
        assertFalse(checkNotNull(model.ended.value).isPast)
    }

    @Test
    fun aTimerOfADeletedDeedIsNotStarted() {
        begin(boxing().copy(deletedOn = today, timer = TimerSpec.Up))
        runBlocking { phone.carryOut(Act.Start(RowRef("box", Keys.ONCE, "box|once", today))) }
        assertTrue(data.runs.isEmpty())
    }

    @Test
    fun aStrangeRowIsIgnored() {
        begin(boxing())
        runBlocking {
            phone.carryOut(Act.Mark(RowRef("нет", "x", "нет|x", today), MarkState.DONE))
            phone.carryOut(Act.Finish("нет|x"))
            phone.carryOut(Act.Timer("нет", true))
        }
        assertTrue(data.marks.isEmpty())
        assertNull(model.failed.value)
    }

    @Test
    fun onlyTheAppItselfCanUseItsWaysIn() {
        val manager = context.packageManager
        assertFalse(
            manager.getReceiverInfo(android.content.ComponentName(context, ActReceiver::class.java), 0).exported,
        )
        assertFalse(
            manager.getReceiverInfo(android.content.ComponentName(context, WakeReceiver::class.java), 0).exported,
        )
        assertFalse(
            manager.getActivityInfo(android.content.ComponentName(context, DoorActivity::class.java), 0).exported,
        )
        val pending = Door.intent(context, Door.Create())
        assertTrue(shadowOf(pending).isImmutable)
        assertNotNull(Intent(context, DoorActivity::class.java).component)
    }
}
