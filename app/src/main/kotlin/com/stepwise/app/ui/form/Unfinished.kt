package com.stepwise.app.ui.form

import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.core.content.edit
import com.stepwise.app.R
import com.stepwise.app.design.Txt
import com.stepwise.app.design.W600
import com.stepwise.app.design.colors
import com.stepwise.app.design.tap
import com.stepwise.app.ui.Route
import com.stepwise.app.ui.scene
import com.stepwise.domain.Backup
import com.stepwise.domain.model.Data
import com.stepwise.domain.model.Item
import kotlinx.datetime.LocalDate
import kotlinx.serialization.KSerializer
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException

/**
 * What was begun in "Создать" and left without saving. It waits on the phone, one for each place it can be begun at,
 * and is not a record: nothing counts it, shows it or copies it.
 */
class Unfinished(
    context: Context,
    private val place: String,
) {
    private val shelf = context.getSharedPreferences("unfinished", Context.MODE_PRIVATE)
    private var isDone = false

    val isHere: Boolean get() = shelf.contains(place)

    fun <T> read(form: KSerializer<T>): T? =
        try {
            shelf.getString(place, null)?.let { Backup.json.decodeFromString(Slip.serializer(form), it).value }
        } catch (_: SerializationException) {
            null
        } catch (_: IllegalArgumentException) {
            null
        }

    /** Null when there is nothing worth keeping. */
    fun <T : Any> keep(
        form: KSerializer<T>,
        value: T?,
    ) {
        if (isDone) return
        shelf.edit {
            if (value == null) {
                remove(place)
            } else {
                val slip = Slip(System.currentTimeMillis(), value)
                putString(place, Backup.json.encodeToString(Slip.serializer(form), slip))
                (shelf.all.keys - place).sortedByDescending(::writtenAt).drop(MOST).forEach(::remove)
            }
        }
    }

    /** Saved, or begun anew: whatever the page still does before it closes is not kept. */
    fun drop() {
        isDone = true
        shelf.edit { remove(place) }
    }

    private fun writtenAt(place: String): Long =
        shelf
            .getString(place, null)
            .orEmpty()
            .substringAfter(AT, "")
            .takeWhile(Char::isDigit)
            .toLongOrNull() ?: 0

    @Serializable
    private data class Slip<T>(
        val at: Long,
        val value: T,
    )

    companion object {
        private const val MOST = 20
        private const val AT = "\"at\":"

        /** The day is not a part of it: ＋ goes on with what was begun, whatever day the calendar shows. */
        fun placeOf(
            route: Route.Create,
            kind: Int,
        ): String =
            listOf(kind, route.listId, route.goalId, route.area, route.title).joinToString("|") { "${it ?: ""}" }
    }
}

/** Keeps [value] at every change; null stands for a page nothing was written on. */
@Composable
fun <T : Any> Keep(
    unfinished: Unfinished?,
    form: KSerializer<T>,
    value: T?,
) = LaunchedEffect(value) { unfinished?.keep(form, value) }

@Composable
fun BegunEarlier(onAnew: () -> Unit) =
    Row(
        Modifier.fillMaxWidth().padding(start = 4.dp, end = 4.dp, top = 8.dp),
        Arrangement.spacedBy(12.dp),
        Alignment.CenterVertically,
    ) {
        Txt(scene.text(R.string.begun_earlier), Modifier.weight(1f), 15, color = colors.second)
        Box(Modifier.heightIn(min = 44.dp).tap(onTap = onAnew), Alignment.Center) {
            Txt(scene.text(R.string.begin_anew), size = 15, weight = W600, color = colors.accent)
        }
    }

/** Time has passed since it was begun: a day may be over, a goal or a list deleted. */
fun Item.asOf(
    today: LocalDate,
    data: Data,
    isRoot: Boolean,
): Item =
    copy(
        createdOn = today,
        parentId = if (isRoot) parentId?.takeIf { data.items[it]?.isLive == true } else parentId,
        goalId = goalId?.takeIf { data.goals[it]?.let { goal -> goal.deletedOn == null } == true },
        attachedListId = attachedListId?.takeIf { data.items[it]?.isLive == true },
        schedule =
            schedule.copy(
                date = schedule.date?.coerceAtLeast(today),
                due = schedule.due?.coerceAtLeast(today),
            ),
    )
