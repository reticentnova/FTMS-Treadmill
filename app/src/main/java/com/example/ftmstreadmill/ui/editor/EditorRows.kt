package com.example.ftmstreadmill.ui.editor

/**
 * The steps as the editor's list shows them. A repeat block is a header, its intervals and a footer, each a row of its
 * own, so one interval can be swiped away, or dragged into, out of and between blocks.
 */
sealed interface EditorRow {
    val key: Long

    /** [number] is what an interval without a name is called; [blockKey] is the repeat block it's in, if any. */
    data class Interval(val segment: DraftSegment, val number: Int, val blockKey: Long?, val index: Int, val siblings: Int) : EditorRow {
        override val key: Long get() = segment.key
    }

    data class BlockStart(val repeat: DraftRepeat) : EditorRow {
        override val key: Long get() = repeat.key
    }

    data class BlockEnd(val repeat: DraftRepeat) : EditorRow {
        override val key: Long get() = endKey(repeat.key)
    }

    companion object {
        /** Step keys are positive, so a block's footer uses its key below zero. */
        fun endKey(blockKey: Long) = -blockKey
    }
}

/** With [folded], each block is only its header: a block is dragged past whole steps, never into another block. */
fun List<DraftStep>.toRows(folded: Boolean = false): List<EditorRow> = buildList {
    var number = 1
    for (step in this@toRows) when (step) {
        is DraftInterval -> add(EditorRow.Interval(step.segment, number++, blockKey = null, index = 0, siblings = 1))
        is DraftRepeat -> {
            add(EditorRow.BlockStart(step))
            if (!folded) {
                step.intervals.forEachIndexed { i, segment ->
                    add(EditorRow.Interval(segment, number + i, step.key, i, step.intervals.size))
                }
                add(EditorRow.BlockEnd(step))
            }
            number += step.intervals.size * step.times
        }
    }
}

/**
 * Moves the row [fromKey] to where the row [toKey] is. An interval joins the block it lands in and leaves the one it
 * came from, except that a block's last interval stays, since a block can't be empty. A block moves past whole steps.
 */
fun List<DraftStep>.moved(fromKey: Long, toKey: Long): List<DraftStep> {
    if (any { it is DraftRepeat && it.key == fromKey }) {
        val from = indexOfFirst { it.key == fromKey }
        val to = indexOfFirst { step ->
            step.key == toKey || step is DraftRepeat && (EditorRow.endKey(step.key) == toKey || step.intervals.any { it.key == toKey })
        }
        return if (to < 0) this else toMutableList().apply { add(to, removeAt(from)) }
    }
    val rows = toRows()
    val from = rows.indexOfFirst { it.key == fromKey && it is EditorRow.Interval }
    val to = rows.indexOfFirst { it.key == toKey }
    if (from < 0 || to < 0) return this
    val steps = rows.toMutableList().apply { add(to, removeAt(from)) }.toSteps()
    return if (steps.any { it is DraftRepeat && it.intervals.isEmpty() }) this else steps
}

private fun List<EditorRow>.toSteps(): List<DraftStep> = buildList {
    var block: MutableList<DraftSegment>? = null
    for (row in this@toSteps) when (row) {
        is EditorRow.BlockStart -> block = mutableListOf()
        is EditorRow.Interval -> block?.add(row.segment) ?: add(DraftInterval(row.segment))
        is EditorRow.BlockEnd -> {
            add(row.repeat.copy(intervals = block.orEmpty().toList()))
            block = null
        }
    }
}

/** A deleted step and where it was: [index] in the repeat block [blockKey], or in the workout. */
data class Removal(val id: Long, val step: DraftStep, val index: Int, val blockKey: Long?)

/** What deleting [key] takes out, or null if it isn't here. A block's last interval takes the block with it. */
fun List<DraftStep>.removal(key: Long, id: Long): Removal? {
    forEachIndexed { i, step ->
        if (step.key == key) return Removal(id, step, i, blockKey = null)
        if (step is DraftRepeat) {
            val j = step.intervals.indexOfFirst { it.key == key }
            if (j >= 0) {
                return if (step.intervals.size == 1) Removal(id, step, i, blockKey = null) else Removal(id, DraftInterval(step.intervals[j]), j, step.key)
            }
        }
    }
    return null
}

fun List<DraftStep>.without(removal: Removal): List<DraftStep> =
    if (removal.blockKey == null) filterNot { it.key == removal.step.key }
    else map { step ->
        if (step is DraftRepeat && step.key == removal.blockKey) step.copy(intervals = step.intervals.filterNot { it.key == removal.step.key }) else step
    }

/** Puts a deleted step back where it was, as closely as later changes allow. */
fun List<DraftStep>.with(removal: Removal): List<DraftStep> {
    val segment = (removal.step as? DraftInterval)?.segment
    if (segment == null || none { it is DraftRepeat && it.key == removal.blockKey }) {
        return toMutableList().apply { add(removal.index.coerceAtMost(size), removal.step) }
    }
    return map { step ->
        if (step is DraftRepeat && step.key == removal.blockKey) {
            step.copy(intervals = step.intervals.toMutableList().apply { add(removal.index.coerceAtMost(size), segment) })
        } else {
            step
        }
    }
}
