package com.stepwise.domain

import com.stepwise.domain.model.DayOrder
import com.stepwise.domain.model.Goal
import com.stepwise.domain.model.GoalEntry
import com.stepwise.domain.model.Item
import com.stepwise.domain.model.Keys
import com.stepwise.domain.model.ListShow
import com.stepwise.domain.model.Mark
import com.stepwise.domain.model.Move
import com.stepwise.domain.model.Pulse
import com.stepwise.domain.model.Record
import com.stepwise.domain.model.Remind
import com.stepwise.domain.model.Repeat
import com.stepwise.domain.model.Schedule
import com.stepwise.domain.model.Session
import com.stepwise.domain.model.Settings
import com.stepwise.domain.model.TimeEntry
import com.stepwise.domain.model.TimerRun
import com.stepwise.domain.model.TimerSpec
import com.stepwise.domain.model.Until
import kotlinx.datetime.LocalDate
import kotlin.math.abs
import kotlin.time.Instant

/**
 * A file from outside can hold anything. A record is taken only if the app could have made it itself: otherwise
 * one strange date or key would be saved first and stop the app at every start after that.
 */
internal object Sound {
    private const val MAX_ID = 200
    private const val MAX_TEXT = 20_000
    private const val MAX_IDS = 20_000
    private const val MAX_COUNT = 10_000
    private const val MAX_SECONDS = 40L * 24 * 60 * 60
    private const val MAX_NUMBER = 1e13
    private val DAYS = LocalDate(1970, 1, 1)..LocalDate(2200, 1, 1)
    private val TIMES = Instant.fromEpochSeconds(0)..Instant.parse("2200-01-01T00:00:00Z")

    fun isTime(at: Instant): Boolean = at in TIMES

    fun check(record: Record): Boolean =
        isText(record.id, MAX_ID) &&
            when (record) {
                is Item -> isItem(record)
                is Mark ->
                    isKey(record.itemId, record.key) &&
                        areDays(record.day, record.learnedOn, record.reviewedOn) &&
                        isNumber(record.amount)
                is TimeEntry -> isEntry(record)
                is Move -> isKey(record.itemId, record.key) && areDays(record.toDay)
                is DayOrder -> areDays(record.day) && record.ids.size <= MAX_IDS
                is Session -> isId(record.id) && isId(record.listId) && areDays(record.day)
                is Goal -> isGoal(record)
                is GoalEntry -> isId(record.goalId) && areDays(record.day) && isNumber(record.amount)
                is Settings -> isSettings(record)
                // What runs on one phone means nothing on another one.
                is TimerRun, is Pulse -> false
            }

    private fun isSettings(settings: Settings): Boolean =
        isText(settings.currency, MAX_ID) && isCount(settings.showBefore, 0)

    private fun isEntry(entry: TimeEntry): Boolean =
        isKey(entry.itemId, entry.key) &&
            isKey(entry.unitId, entry.unitKey) &&
            areDays(entry.day) &&
            entry.seconds in 0..MAX_SECONDS &&
            entry.start?.let(::isTime) != false

    private fun isItem(item: Item): Boolean =
        isId(item.id) &&
            isText(item.title) &&
            isText(item.note) &&
            areDays(item.createdOn, item.pausedOn, item.archivedOn, item.deletedOn) &&
            isNumber(item.position) &&
            isNumber(item.goalAmount) &&
            (listOf(item.schedule) + item.earlier.mapNotNull { it.schedule }).all(::isSchedule) &&
            item.earlier.all { it.until in DAYS } &&
            isShow(item.show) &&
            (item.timer as? TimerSpec.Down)?.let { it.seconds in 1..MAX_SECONDS } != false

    private fun isGoal(goal: Goal): Boolean =
        isId(goal.id) &&
            isText(goal.title) &&
            isText(goal.note) &&
            isText(goal.unit, MAX_ID) &&
            areDays(goal.createdOn, goal.deadline, goal.pausedOn, goal.reachedOn, goal.archivedOn, goal.deletedOn) &&
            isNumber(goal.target) &&
            isNumber(goal.position)

    private fun isSchedule(schedule: Schedule): Boolean =
        areDays(schedule.date, schedule.due) &&
            isCount(schedule.showBefore, 0) &&
            isRepeat(schedule.repeat) &&
            when (val until = schedule.until) {
                Until.Always -> true
                is Until.Date -> areDays(until.last)
                is Until.Times -> isCount(until.count)
            } &&
            (schedule.remind as? Remind.Before)?.let { isCount(it.minutes, 0) } != false

    private fun isRepeat(repeat: Repeat?): Boolean =
        when (repeat) {
            null -> true
            is Repeat.EveryDays -> isCount(repeat.days)
            is Repeat.Weekdays -> repeat.days.isNotEmpty()
            is Repeat.Dates -> repeat.dates.size in 1..MAX_COUNT && repeat.dates.all { it in DAYS }
            is Repeat.Circle -> isCount(repeat.restDays, 0)
        }

    private fun isShow(show: ListShow): Boolean =
        show !is ListShow.Parts || (isCount(show.count) && isCount(show.relearnAfter))

    private fun isKey(
        itemId: String,
        key: String,
    ): Boolean =
        isId(itemId) &&
            isText(key, MAX_ID) &&
            (key == Keys.ONCE || Keys.sessionId(key) != null || dayOf(key)?.let { it in DAYS } == true)

    private fun dayOf(key: String): LocalDate? =
        try {
            LocalDate.parse(key)
        } catch (_: IllegalArgumentException) {
            null
        }

    /** The sign that joins an id with a key can't be inside an id. */
    private fun isId(id: String): Boolean = id.isNotEmpty() && isText(id, MAX_ID) && '|' !in id

    private fun isText(
        text: String,
        most: Int = MAX_TEXT,
    ): Boolean = text.length <= most

    private fun areDays(vararg days: LocalDate?): Boolean = days.all { it == null || it in DAYS }

    private fun isNumber(number: Double?): Boolean = number == null || (number.isFinite() && abs(number) <= MAX_NUMBER)

    private fun isCount(
        count: Int?,
        least: Int = 1,
    ): Boolean = count == null || count in least..MAX_COUNT
}
