package com.stepwise.domain

import com.stepwise.domain.model.Change
import com.stepwise.domain.model.Data
import com.stepwise.domain.model.Goal
import com.stepwise.domain.model.Item
import com.stepwise.domain.model.Move
import com.stepwise.domain.model.Pulse
import com.stepwise.domain.model.Record
import com.stepwise.domain.model.Settings
import com.stepwise.domain.model.TimerRun
import com.stepwise.domain.model.put
import kotlinx.datetime.LocalDate
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlin.time.Instant

/** The file with everything the person has, and the form records are stored in. */
object Backup {
    private const val FORMAT = "stepwise"
    private const val VERSION = 1
    private const val MAX_DEPTH = 8

    val json =
        Json {
            ignoreUnknownKeys = true
            encodeDefaults = false
            classDiscriminator = "type"
        }

    @Serializable
    @SerialName("backup")
    data class File(
        val format: String = "",
        val version: Int = 0,
        val savedAt: Instant? = null,
        val records: List<Record> = emptyList(),
    )

    fun write(
        data: Data,
        now: Instant,
    ): String {
        val records = data.all.filter { it !is TimerRun && it !is Pulse }
        val head = Json { classDiscriminator = "type" }
        return head.encodeToString(File.serializer(), File(FORMAT, VERSION, now, records))
    }

    /** Null when the text is not a file made by this app, or was made by a newer version of it. */
    fun read(text: String): File? =
        try {
            json
                .decodeFromString(File.serializer(), text)
                .takeIf { it.format == FORMAT && it.version in 1..VERSION }
                ?.let(::cleaned)
        } catch (_: SerializationException) {
            null
        } catch (_: IllegalArgumentException) {
            null
        }

    /** Strange records are left out and the rest is still taken; a file with nothing but them is not a copy. */
    private fun cleaned(file: File): File? {
        val sound = file.records.filter(Sound::check)
        if (sound.isEmpty() && file.records.isNotEmpty()) return null
        return file.copy(savedAt = file.savedAt?.takeIf(Sound::isTime), records = sound)
    }

    /**
     * Adds only what is missing. What is on the phone is not changed, deleted or doubled; what was deleted there is
     * missing too and comes back.
     */
    fun merge(
        data: Data,
        file: File,
    ): List<Change> {
        val here = data.all.map { it::class to it.id }.toSet()
        val isUntouched = data.settings.copy(welcomed = false) == Settings()
        val added =
            file.records.mapNotNull { record ->
                val isHere = (record::class to record.id) in here
                when (record) {
                    is Item -> record.takeIf { !isHere || isBack(record.deletedOn, data.items[record.id]?.deletedOn) }
                    is Goal -> record.takeIf { !isHere || isBack(record.deletedOn, data.goals[record.id]?.deletedOn) }
                    is Settings -> record.copy(welcomed = true).takeIf { isUntouched && it != data.settings }
                    // An old "Перенести" would pull a deed away from the day it has now.
                    is Move ->
                        record.takeIf {
                            !isHere &&
                                data.items[record.itemId].let { it == null || it.deletedOn != null }
                        }
                    else -> record.takeIf { !isHere }
                }
            }
        val all = data.items + added.filterIsInstance<Item>().associateBy { it.id }
        return added.map { put(if (it is Item) held(it, all) else it) }
    }

    private fun isBack(
        inFile: LocalDate?,
        here: LocalDate?,
    ): Boolean = inFile == null && here != null

    /** What would hold itself, or is held by nothing, stands on its own. */
    private fun held(
        item: Item,
        all: Map<String, Item>,
    ): Item {
        val above = generateSequence(item.parentId) { all[it]?.parentId }.take(MAX_DEPTH + 1).toList()
        val isRight = above.size <= MAX_DEPTH && item.id !in above && above.all { it in all }
        return if (isRight) item else item.copy(parentId = null)
    }
}
