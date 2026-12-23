package com.stepwise.app.calendar

import android.Manifest
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.content.pm.PackageManager
import android.database.Cursor
import android.provider.CalendarContract.Calendars
import android.provider.CalendarContract.Events
import androidx.core.content.ContextCompat
import com.stepwise.core.model.Task
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.datetime.LocalDate
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset
import javax.inject.Inject
import java.time.LocalDate as JavaDate
import java.time.LocalTime as JavaTime

internal data class CalendarEvent(
    val id: Long,
    val date: LocalDate,
    val start: Long,
    val end: Long,
    val allDay: Boolean,
    val zone: String,
)

private const val SECONDS_PER_MINUTE = 60L

private fun Cursor.long(column: String) = getLong(getColumnIndexOrThrow(column))

private fun Cursor.text(column: String): String? = getString(getColumnIndexOrThrow(column))

internal val calendarPermissions = arrayOf(Manifest.permission.READ_CALENDAR, Manifest.permission.WRITE_CALENDAR)

internal fun Context.hasCalendarPermission(): Boolean =
    calendarPermissions.all { ContextCompat.checkSelfPermission(this, it) == PackageManager.PERMISSION_GRANTED }

internal class PhoneCalendarProvider
    @Inject
    constructor(
        @ApplicationContext private val context: Context,
    ) {
        private val resolver = context.contentResolver

        val hasPermission get() = context.hasCalendarPermission()

        fun writableCalendars(): List<PhoneCalendar> {
            val columns =
                arrayOf(Calendars._ID, Calendars.CALENDAR_DISPLAY_NAME, Calendars.ACCOUNT_NAME, Calendars.ACCOUNT_TYPE)
            val selection = "${Calendars.CALENDAR_ACCESS_LEVEL} >= ?"
            val args = arrayOf(Calendars.CAL_ACCESS_CONTRIBUTOR.toString())
            return checkNotNull(resolver.query(Calendars.CONTENT_URI, columns, selection, args, null)).use { rows ->
                buildList {
                    while (rows.moveToNext()) {
                        add(
                            PhoneCalendar(
                                rows.long(Calendars._ID),
                                checkNotNull(rows.text(Calendars.CALENDAR_DISPLAY_NAME)),
                                checkNotNull(rows.text(Calendars.ACCOUNT_NAME)),
                                checkNotNull(rows.text(Calendars.ACCOUNT_TYPE)),
                            ),
                        )
                    }
                }
            }
        }

        fun read(link: CalendarLink): List<CalendarEvent> {
            val columns =
                arrayOf(
                    Events._ID,
                    Events.DTSTART,
                    Events.ALL_DAY,
                    Events.DELETED,
                    Events.RRULE,
                    Events.RDATE,
                    Events.DTEND,
                    Events.EVENT_TIMEZONE,
                )
            return checkNotNull(
                resolver.query(Events.CONTENT_URI, columns, identitySelection, identityArgs(link), null),
            ).use { rows ->
                buildList {
                    while (rows.moveToNext()) {
                        if (rows.long(Events.DELETED) != 0L) continue
                        check(rows.text(Events.RRULE).isNullOrEmpty() && rows.text(Events.RDATE).isNullOrEmpty())
                        val allDay = rows.long(Events.ALL_DAY) != 0L
                        check(allDay == (link.minutes == null))
                        val zone = if (allDay) ZoneOffset.UTC else ZoneId.of(link.zone)
                        val eventZone = checkNotNull(rows.text(Events.EVENT_TIMEZONE))
                        check(ZoneId.of(eventZone).normalized() == zone.normalized())
                        val start = rows.long(Events.DTSTART)
                        val local = Instant.ofEpochMilli(start).atZone(zone)
                        val date = local.toLocalDate()
                        val expectedEnd =
                            if (allDay) {
                                date
                                    .plusDays(1)
                                    .atStartOfDay(ZoneOffset.UTC)
                                    .toInstant()
                                    .toEpochMilli()
                            } else {
                                check(local.toLocalTime() == JavaTime.parse(checkNotNull(link.time).toString()))
                                Instant
                                    .ofEpochMilli(start)
                                    .plusSeconds(checkNotNull(link.minutes) * SECONDS_PER_MINUTE)
                                    .toEpochMilli()
                            }
                        check(rows.long(Events.DTEND) == expectedEnd)
                        add(
                            CalendarEvent(
                                rows.long(Events._ID),
                                LocalDate.parse(date.toString()),
                                start,
                                expectedEnd,
                                allDay,
                                eventZone,
                            ),
                        )
                    }
                }
            }
        }

        fun hasLiveRow(link: CalendarLink): Boolean {
            val id = checkNotNull(link.event)
            val projection = arrayOf(Events.DELETED)
            val where = "${Events._ID} = ? AND ${Events.CALENDAR_ID} = ?"
            val args = arrayOf(id.toString(), link.calendar.id.toString())
            return checkNotNull(resolver.query(Events.CONTENT_URI, projection, where, args, null)).use { rows ->
                rows.moveToFirst() && rows.getInt(0) == 0
            }
        }

        fun prepareInsert(
            link: CalendarLink,
            task: Task,
        ): ContentValues {
            val data = eventValues(link, task)
            data.put(Events.CALENDAR_ID, link.calendar.id)
            data.put(Events.TITLE, task.title)
            data.put(Events.CUSTOM_APP_PACKAGE, context.packageName)
            data.put(Events.CUSTOM_APP_URI, link.marker)
            return data
        }

        fun insert(data: ContentValues): Long =
            ContentUris.parseId(checkNotNull(resolver.insert(Events.CONTENT_URI, data)))

        fun move(
            link: CalendarLink,
            event: CalendarEvent,
            task: Task,
        ) {
            check(
                resolver.update(
                    Events.CONTENT_URI,
                    eventValues(link, task),
                    unchangedEventSelection,
                    unchangedArgs(link, event),
                ) == 1,
            )
        }

        fun delete(
            link: CalendarLink,
            event: CalendarEvent,
        ) {
            check(resolver.delete(Events.CONTENT_URI, unchangedEventSelection, unchangedArgs(link, event)) == 1)
        }

        private fun eventValues(
            link: CalendarLink,
            task: Task,
        ): ContentValues {
            val date = JavaDate.parse(checkNotNull(task.date).toString())
            val allDay = link.minutes == null
            check(allDay == (task.time == null))
            val zone = if (allDay) ZoneOffset.UTC else ZoneId.of(link.zone)
            val time = task.time?.let { JavaTime.parse(it.toString()) } ?: JavaTime.MIDNIGHT
            val local = date.atTime(time)
            val offset = zone.rules.getValidOffsets(local).singleOrNull()
            checkNotNull(offset)
            val start = local.toInstant(offset)
            val end =
                if (allDay) {
                    date.plusDays(1).atStartOfDay(ZoneOffset.UTC).toInstant()
                } else {
                    start.plusSeconds(checkNotNull(link.minutes) * SECONDS_PER_MINUTE)
                }
            return ContentValues().apply {
                put(Events.DTSTART, start.toEpochMilli())
                put(Events.DTEND, end.toEpochMilli())
                put(Events.EVENT_TIMEZONE, if (allDay) "UTC" else zone.id)
                put(Events.ALL_DAY, if (allDay) 1 else 0)
            }
        }

        private val identitySelection =
            "${Events.CALENDAR_ID} = ? AND ${Events.CUSTOM_APP_PACKAGE} = ? AND ${Events.CUSTOM_APP_URI} = ?"

        private val unchangedEventSelection =
            "$identitySelection AND ${Events._ID} = ? AND ${Events.DTSTART} = ? AND ${Events.DTEND} = ? " +
                "AND ${Events.ALL_DAY} = ? " +
                "AND ${Events.EVENT_TIMEZONE} = ? AND ${Events.DELETED} = 0 " +
                "AND (${Events.RRULE} IS NULL OR ${Events.RRULE} = '') " +
                "AND (${Events.RDATE} IS NULL OR ${Events.RDATE} = '')"

        private fun identityArgs(link: CalendarLink) =
            arrayOf(link.calendar.id.toString(), context.packageName, link.marker)

        private fun unchangedArgs(
            link: CalendarLink,
            event: CalendarEvent,
        ) = identityArgs(link) +
            arrayOf(
                event.id.toString(),
                event.start.toString(),
                event.end.toString(),
                if (event.allDay) "1" else "0",
                event.zone,
            )
    }
