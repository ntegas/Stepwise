package com.stepwise.domain.engine

import com.stepwise.domain.model.Data
import com.stepwise.domain.model.Goal
import com.stepwise.domain.model.Item
import com.stepwise.domain.model.ListShow
import com.stepwise.domain.model.Repeat

/** What was found, the closest first in each group. */
data class Found(
    val deeds: List<Item>,
    val lists: List<Item>,
    val goals: List<Goal>,
) {
    val isEmpty: Boolean get() = deeds.isEmpty() && lists.isEmpty() && goals.isEmpty()
}

/** Finds by any part of a name. An empty question shows everything there is. */
class Search(
    private val data: Data,
) {
    fun find(question: String): Found {
        val asked = plain(question.trim())
        val items = data.items.values.filter { item -> item.isLive && data.ancestors(item).all { it.isLive } }
        val (lists, deeds) = items.partition { it.isList || it.schedule.repeat is Repeat.Circle }
        // A hundred words of one list would hide everything else until something is typed.
        val shown = if (asked.isEmpty()) deeds.filter { !isWordOfList(it) } else deeds
        return Found(
            ranked(shown.sortedBy { data.isClosed(it) }, asked) { it.title },
            ranked(lists.sortedBy { it.position }, asked) { it.title },
            ranked(
                data.goals.values
                    .filter { it.isLive }
                    .sortedBy { it.position },
                asked,
            ) { it.title },
        )
    }

    private fun isWordOfList(item: Item): Boolean = data.parent(item)?.show is ListShow.Parts

    private fun <T> ranked(
        all: List<T>,
        asked: String,
        name: (T) -> String,
    ): List<T> =
        if (asked.isEmpty()) {
            all
        } else {
            all
                .filter {
                    rank(name(it), asked) != null
                }.sortedBy { rank(name(it), asked) }
        }

    companion object {
        private const val STARTS = 0
        private const val WORD = 1
        private const val INSIDE = 2

        /** Letters are compared without case, and "ё" is "е". The length stays, so places match the name. */
        private fun plain(text: String): String =
            buildString {
                text.forEach {
                    append(
                        it.lowercaseChar().let { letter ->
                            if (letter ==
                                'ё'
                            ) {
                                'е'
                            } else {
                                letter
                            }
                        },
                    )
                }
            }

        /** Where [question] stands in [name], to show it there; the start of a word goes first. */
        fun place(
            name: String,
            question: String,
        ): IntRange? {
            val asked = plain(question.trim())
            val text = plain(name)
            if (asked.isEmpty()) return null
            val places =
                generateSequence(
                    text.indexOf(asked),
                ) { text.indexOf(asked, it + 1) }.takeWhile { it >= 0 }.toList()
            val at = places.firstOrNull { it == 0 || !text[it - 1].isLetterOrDigit() } ?: places.firstOrNull()
            return at?.let { it until it + asked.length }
        }

        private fun rank(
            name: String,
            question: String,
        ): Int? {
            val at = place(name, question)?.first ?: return null
            return if (at == 0) {
                STARTS
            } else if (!name[at - 1].isLetterOrDigit()) {
                WORD
            } else {
                INSIDE
            }
        }
    }
}
