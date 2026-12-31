package com.stepwise.app.phone

import android.app.Activity
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Bundle
import com.stepwise.app.App
import com.stepwise.app.MainActivity
import com.stepwise.app.RowRef
import com.stepwise.domain.model.MarkState
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** Where a notification or the widget leads inside the app. */
@Serializable
sealed interface Door {
    @Serializable
    data object Today : Door

    @Serializable
    data class Create(
        val day: String? = null,
    ) : Door

    @Serializable
    data class Open(
        val at: RowRef,
        val isTime: Boolean = false,
    ) : Door

    @Serializable
    data class Run(
        val at: RowRef,
    ) : Door

    @Serializable
    data class Move(
        val at: RowRef,
    ) : Door

    /** Marks the deed partly done and opens its time. */
    @Serializable
    data class Partly(
        val at: RowRef,
    ) : Door

    val row: RowRef?
        get() =
            when (this) {
                Today, is Create -> null
                is Open -> at
                is Run -> at
                is Move -> at
                is Partly -> at
            }

    companion object {
        fun open(
            context: Context,
            door: Door,
        ): Intent = Intent(context, DoorActivity::class.java).withBody(Json.encodeToString(serializer(), door))

        fun intent(
            context: Context,
            door: Door,
        ): PendingIntent =
            PendingIntent.getActivity(
                context,
                0,
                open(context, door),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
    }
}

/**
 * The way in from outside. The main page is open to every app on the phone, so it reads nothing from the intent
 * that opens it; this one is not exported and passes the place on inside the process.
 */
class DoorActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val app = application as App
        bodyOf<Door>(intent)?.let { door ->
            if (door is Door.Partly) {
                app.model.actions.set(door.at, MarkState.PARTIAL)
                app.model.enter(Door.Open(door.at, isTime = true))
            } else {
                // A button does not take its notification away by itself.
                door.row?.let(app.phone::dismiss)
                app.model.enter(door)
            }
        }
        startActivity(Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        finish()
    }
}
