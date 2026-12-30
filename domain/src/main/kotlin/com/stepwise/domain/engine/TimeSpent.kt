package com.stepwise.domain.engine

import com.stepwise.domain.model.Data
import com.stepwise.domain.model.Keys
import com.stepwise.domain.model.Mark
import com.stepwise.domain.model.TimeEntry
import com.stepwise.domain.model.TimeSource

/**
 * Adds time up so that nothing is counted twice: a plank inside an hour of boxing does not make it longer,
 * and time typed by hand for the whole replaces what was measured inside it.
 */
class TimeSpent(
    private val data: Data,
) {
    /** Only occurrences with an answer count: taking the mark away takes its time back. */
    fun isCounted(entry: TimeEntry): Boolean = data.mark(entry.itemId, entry.key) != null

    fun of(entries: Collection<TimeEntry>): Long =
        entries
            .filter(::isCounted)
            .groupBy(::wholeOf)
            .values
            .sumOf(::ofUnit)

    /** The occurrence inside which time may overlap. Lines of a list stand on their own, whatever row they were in. */
    fun wholeOf(entry: TimeEntry): String {
        val isListRow = data.items[entry.unitId]?.isList == true && Keys.sessionId(entry.unitKey) == null
        if (!isListRow) return Mark.idOf(entry.unitId, entry.unitKey)
        val top = chain(entry).takeWhile { data.items[it]?.isList != true }.last()
        return Mark.idOf(top, entry.key)
    }

    fun ofLine(line: Line): Long {
        val lines = linesOf(line).distinctBy { it.id }
        return ofUnit(lines.flatMap { data.entriesOf(it.item.id, it.key) }.filter(::isCounted))
    }

    private fun linesOf(line: Line): List<Line> = line.steps.flatMap(::linesOf) + line

    private fun ofUnit(entries: List<TimeEntry>): Long {
        val manual = entries.filter { it.source == TimeSource.MANUAL }
        val replaced = manual.map { it.itemId }.toSet()
        val rest = entries.filter { entry -> chain(entry).none { it in replaced } }
        val inner = manual.filter { entry -> chain(entry).drop(1).none { it in replaced } }
        return inner.sumOf { it.seconds } + union(rest)
    }

    private fun chain(entry: TimeEntry): Sequence<String> {
        val item = data.items[entry.itemId] ?: return sequenceOf(entry.itemId)
        return sequenceOf(item.id) + data.ancestors(item).map { it.id }
    }

    private fun union(entries: List<TimeEntry>): Long {
        val loose = entries.filter { it.start == null }.sumOf { it.seconds }
        var total = 0L
        var end = Long.MIN_VALUE
        for ((from, to) in entries.mapNotNull(::span).sortedBy { it.first }) {
            total += (to - maxOf(from, end)).coerceAtLeast(0)
            end = maxOf(end, to)
        }
        return loose + total
    }

    private fun span(entry: TimeEntry): Pair<Long, Long>? = entry.start?.epochSeconds?.let { it to it + entry.seconds }
}
