package com.stepwise.app.phone

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.net.Uri
import com.stepwise.app.App
import com.stepwise.app.RowRef
import com.stepwise.domain.model.MarkState
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json

/**
 * A button outside of the app. It names the state it leads to, not "turn it around", so a second tap or an old
 * button that is still on the screen changes nothing.
 */
@Serializable
sealed interface Act {
    @Serializable
    data class Mark(
        val at: RowRef,
        val state: MarkState?,
    ) : Act

    @Serializable
    data class Dismiss(
        val at: RowRef,
    ) : Act

    @Serializable
    data class Start(
        val at: RowRef,
    ) : Act

    @Serializable
    data class Timer(
        val runId: String,
        val isOn: Boolean,
    ) : Act

    @Serializable
    data class Finish(
        val runId: String,
    ) : Act

    @Serializable
    data class Confirm(
        val runId: String,
    ) : Act
}

/** Carries a small object inside an intent of the app to itself. */
internal const val BODY = "body"

internal inline fun <reified T> bodyOf(intent: Intent?): T? =
    try {
        intent?.getStringExtra(BODY)?.let { Json.decodeFromString<T>(it) }
    } catch (_: SerializationException) {
        null
    } catch (_: IllegalArgumentException) {
        null
    }

/** Intents that differ only in extras are one and the same to Android, so the body also stands in the address. */
internal fun Intent.withBody(body: String): Intent = setData(Uri.fromParts("stepwise", body, null)).putExtra(BODY, body)

/** The buttons of the notifications. Not exported: only the intents made here can reach it. */
class ActReceiver : BroadcastReceiver() {
    override fun onReceive(
        context: Context,
        intent: Intent,
    ) {
        val act = bodyOf<Act>(intent) ?: return
        val app = context.applicationContext as App
        val pending = goAsync()
        app.scope.launch {
            try {
                app.phone.carryOut(act)
            } finally {
                pending.finish()
            }
        }
    }

    companion object {
        fun intent(
            context: Context,
            act: Act,
        ): PendingIntent =
            PendingIntent.getBroadcast(
                context,
                0,
                Intent(context, ActReceiver::class.java).withBody(Json.encodeToString(Act.serializer(), act)),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
    }
}

/** The clock of the phone: an alarm, a restart, a new time or time zone. */
class WakeReceiver : BroadcastReceiver() {
    override fun onReceive(
        context: Context,
        intent: Intent,
    ) {
        val app = context.applicationContext as App
        val pending = goAsync()
        app.scope.launch {
            try {
                app.phone.wake()
            } finally {
                pending.finish()
            }
        }
    }
}
