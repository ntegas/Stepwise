package com.stepwise.app.widget

import android.content.Context
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.glance.GlanceId
import androidx.glance.action.ActionParameters
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.state.updateAppWidgetState
import androidx.glance.appwidget.updateAll
import androidx.glance.currentState
import com.stepwise.app.App
import com.stepwise.app.Moment
import com.stepwise.app.phone.Act
import com.stepwise.app.phone.wordsOf
import kotlinx.datetime.LocalDate
import kotlinx.datetime.toLocalDateTime
import kotlinx.serialization.json.Json
import kotlin.time.Clock

/** Rows folded or unfolded by hand: "+" or "-" before the id. Each widget keeps its own. */
internal val TURNED = stringSetPreferencesKey("turned")

/** The day turned to and the day this was done, "2026-12-31>2027-01-02": on a new day the widget shows today again. */
internal val SHOWN = stringPreferencesKey("shown")

internal fun shownDay(
    kept: String?,
    today: LocalDate,
): LocalDate = kept?.takeIf { it.startsWith("$today>") }?.let { LocalDate.parse(it.substringAfter('>')) } ?: today

/** The day on the home screen: marks, steps, notes and timers work without opening the app. */
class DayWidget : GlanceAppWidget() {
    /** The person makes it as tall as they like, from two rows to the whole screen. */
    override val sizeMode = SizeMode.Exact

    override suspend fun provideGlance(
        context: Context,
        id: GlanceId,
    ) {
        val app = context.applicationContext as App
        app.model.load()
        provideContent {
            val data by app.model.data.collectAsState()
            val state = data ?: return@provideContent
            val turned = currentState(TURNED).orEmpty()
            val now = Clock.System.now()
            val words = remember(state.settings) { wordsOf(context, state.settings) }
            val moment = Moment(state, now, app.model.zone())
            WidgetFrame(moment, words, turned, shownDay(currentState(SHOWN), moment.today)) { DayContent(it) }
        }
    }
}

class DayWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget = DayWidget()
}

suspend fun updateWidgets(context: Context) = DayWidget().updateAll(context)

internal val ACT = ActionParameters.Key<String>("act")
internal val ROW = ActionParameters.Key<String>("row")
internal val DAY = ActionParameters.Key<String>("day")

/** A mark or a timer. It goes the same way as a button of a notification. */
class ActCallback : ActionCallback {
    override suspend fun onAction(
        context: Context,
        glanceId: GlanceId,
        parameters: ActionParameters,
    ) {
        val act = parameters[ACT]?.let { Json.decodeFromString(Act.serializer(), it) } ?: return
        (context.applicationContext as App).phone.carryOut(act)
    }
}

/** Turns this widget to another day. */
class DayCallback : ActionCallback {
    override suspend fun onAction(
        context: Context,
        glanceId: GlanceId,
        parameters: ActionParameters,
    ) {
        val day = parameters[DAY]?.let(LocalDate::parse) ?: return
        val zone = (context.applicationContext as App).model.zone()
        val today =
            Clock.System
                .now()
                .toLocalDateTime(zone)
                .date
        updateAppWidgetState(context, glanceId) { it[SHOWN] = "$today>${maxOf(day, today)}" }
        DayWidget().update(context, glanceId)
    }
}

/** Unfolds or folds a row of this widget. */
class TurnCallback : ActionCallback {
    override suspend fun onAction(
        context: Context,
        glanceId: GlanceId,
        parameters: ActionParameters,
    ) {
        val row = parameters[ROW] ?: return
        updateAppWidgetState(context, glanceId) { state ->
            val turned = state[TURNED].orEmpty()
            val others = turned.filter { it.drop(1) != row.drop(1) }
            // Yesterday's rows never come back, so only the last ones are kept.
            state[TURNED] = (others.takeLast(MAX_TURNED) + row).toSet()
        }
        DayWidget().update(context, glanceId)
    }

    private companion object {
        const val MAX_TURNED = 60
    }
}
