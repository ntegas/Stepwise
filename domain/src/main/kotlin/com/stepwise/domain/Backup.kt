package com.stepwise.domain

import com.stepwise.domain.model.Change
import com.stepwise.domain.model.Data
import com.stepwise.domain.model.Pulse
import com.stepwise.domain.model.Record
import com.stepwise.domain.model.Settings
import com.stepwise.domain.model.TimerRun
import com.stepwise.domain.model.put
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlin.time.Instant

/** The file with everything the person has, and the form records are stored in. */
object Backup {
    private const val FORMAT = "stepwise"
    private const val VERSION = 1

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
            json.decodeFromString(File.serializer(), text).takeIf { it.format == FORMAT && it.version in 1..VERSION }
        } catch (_: SerializationException) {
            null
        } catch (_: IllegalArgumentException) {
            null
        }

    /** Adds only what is missing: nothing on the phone is changed, deleted or doubled. */
    fun merge(
        data: Data,
        file: File,
    ): List<Change> {
        val here = data.all.map { it::class to it.id }.toSet()
        val isFresh = data.items.isEmpty() && data.goals.isEmpty()
        return file.records
            .filter { record -> (record::class to record.id) !in here || (record is Settings && isFresh) }
            .map(::put)
    }
}
