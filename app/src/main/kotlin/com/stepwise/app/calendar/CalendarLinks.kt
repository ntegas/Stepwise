package com.stepwise.app.calendar

import android.content.Context
import com.stepwise.core.model.TaskId
import com.stepwise.core.model.UserId
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime
import org.json.JSONObject
import javax.inject.Inject

internal data class PhoneCalendar(
    val id: Long,
    val name: String,
    val account: String,
    val type: String,
) {
    fun matches(other: PhoneCalendar?): Boolean =
        other != null && id == other.id && account == other.account && type == other.type
}

internal data class CalendarLink(
    val task: TaskId,
    val calendar: PhoneCalendar,
    val marker: String,
    val zone: String,
    val minutes: Int?,
    val time: LocalTime?,
    val date: LocalDate,
    val event: Long? = null,
)

/** Device-local bookkeeping. One entry is committed before the provider insert is attempted. */
internal class CalendarLinks
    @Inject
    constructor(
        @ApplicationContext context: Context,
    ) {
        private val prefs = context.getSharedPreferences("stepwise_calendar_links", Context.MODE_PRIVATE)

        fun all(owner: UserId): List<CalendarLink> =
            prefs.all.filterKeys { it.startsWith(prefix(owner)) }.values.map { value ->
                val json = JSONObject(value as String)
                CalendarLink(
                    task = TaskId(json.getString("task")),
                    calendar = json.getJSONObject("calendar").toCalendar(),
                    marker = json.getString("marker"),
                    zone = json.getString("zone"),
                    minutes = if (json.has("minutes")) json.getInt("minutes") else null,
                    time = if (json.has("time")) LocalTime.parse(json.getString("time")) else null,
                    date = LocalDate.parse(json.getString("date")),
                    event = if (json.has("event")) json.getLong("event") else null,
                )
            }

        fun put(
            owner: UserId,
            link: CalendarLink,
        ) {
            val json =
                JSONObject()
                    .put("task", link.task.value)
                    .put("calendar", link.calendar.toJson())
                    .put("marker", link.marker)
                    .put("zone", link.zone)
                    .put("date", link.date.toString())
                    .put("minutes", link.minutes)
                    .put("time", link.time?.toString())
                    .put("event", link.event)
            check(prefs.edit().putString(prefix(owner) + link.task.value, json.toString()).commit())
        }

        fun getSelection(owner: UserId): PhoneCalendar? =
            prefs.getString("calendar:${owner.value}", null)?.let { JSONObject(it).toCalendar() }

        fun select(
            owner: UserId,
            calendar: PhoneCalendar,
        ) {
            check(prefs.edit().putString("calendar:${owner.value}", calendar.toJson().toString()).commit())
        }

        fun remove(
            owner: UserId,
            id: TaskId,
        ) {
            check(prefs.edit().remove(prefix(owner) + id.value).commit())
        }

        /**
         * Wipes every stored link and calendar selection for every owner - the Calendar-link
         * counterpart to [com.stepwise.domain.repository.LocalDataEraser.eraseAll]'s own
         * unscoped "clear the whole local database" semantics (this app has no per-owner
         * scoping at that layer either, matching its single-account-per-device model). Called
         * from [com.stepwise.app.calendar.CalendarAwareLocalDataEraser] so Delete Account also
         * removes this device-local bookkeeping, not just Room - found missing by this
         * project's own security review of the FB-W13 calendar batch.
         */
        fun clearAll() {
            check(prefs.edit().clear().commit())
        }

        private fun prefix(owner: UserId) = "link:${owner.value}:"

        private fun PhoneCalendar.toJson() =
            JSONObject()
                .put("id", id)
                .put("name", name)
                .put("account", account)
                .put("type", type)

        private fun JSONObject.toCalendar() =
            PhoneCalendar(getLong("id"), getString("name"), getString("account"), getString("type"))
    }
