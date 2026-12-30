package com.stepwise.app.ui.form

import androidx.compose.runtime.saveable.Saver
import com.stepwise.domain.Backup
import com.stepwise.domain.model.Data
import com.stepwise.domain.model.Item
import kotlinx.serialization.Serializable

/** A deed with its steps while it is being written; nothing is stored until the person saves it. */
@Serializable
data class Draft(
    val rootId: String,
    val items: List<Item>,
    /** Steps that were taken out here and have to be deleted when the draft is saved. */
    val removed: Set<String> = emptySet(),
) {
    val root: Item get() = item(rootId)

    fun item(id: String): Item = items.first { it.id == id }

    fun has(id: String): Boolean = items.any { it.id == id }

    fun children(id: String): List<Item> =
        items.filter { it.parentId == id && it.id != rootId && it.archivedOn == null }.sortedBy { it.position }

    fun put(item: Item): Draft =
        copy(items = if (has(item.id)) items.map { if (it.id == item.id) item else it } else items + item)

    fun remove(id: String): Draft {
        val gone = branch(id)
        return copy(items = items.filter { it.id !in gone }, removed = removed + id)
    }

    fun order(ids: List<String>): Draft =
        copy(items = items.map { if (it.id in ids) it.copy(position = ids.indexOf(it.id).toDouble()) else it })

    /** Nothing was written into this step: neither a name nor anything inside. */
    fun isEmptyStep(id: String): Boolean = item(id).title.isBlank() && children(id).none { it.title.isNotBlank() }

    /** Names are trimmed and steps left without a name are dropped. */
    fun cleaned(): Draft {
        val named = items.filter { it.id == rootId || !isEmptyStep(it.id) }
        val ids = named.map { it.id }.toSet()
        val whole = named.filter { it.id == rootId || it.parentId in ids }
        return copy(items = whole.map { it.copy(title = it.title.trim(), note = it.note.trim()) })
    }

    private fun branch(id: String): Set<String> =
        items.filter { it.parentId == id && it.id != rootId }.flatMap { branch(it.id) }.toSet() + id

    companion object {
        fun of(
            data: Data,
            item: Item,
        ): Draft {
            fun branch(at: Item): List<Item> = listOf(at) + data.childrenWithArchived(at.id).flatMap(::branch)
            return Draft(item.id, branch(item))
        }

        /** Survives a turn of the phone and the system closing the app in the background. */
        val ITEM_SAVER =
            Saver<Item, String>(
                { Backup.json.encodeToString(Item.serializer(), it) },
                { Backup.json.decodeFromString(Item.serializer(), it) },
            )

        val SAVER =
            Saver<Draft, String>(
                { Backup.json.encodeToString(serializer(), it) },
                { Backup.json.decodeFromString(serializer(), it) },
            )
    }
}
