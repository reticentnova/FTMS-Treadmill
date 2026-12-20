package com.example.ftmstreadmill.workout

import com.example.ftmstreadmill.workout.model.ProgramItem

/** A week as the builder shows it: its runs in order, and whether it repeats the week before. */
data class EditWeek(val isRepeat: Boolean, val runs: List<ProgramItem>)

/** Pure helpers that turn a rearranged program back into numbered items. Dates are left to [ProgramScheduler]. */
object ProgramEdit {

    /**
     * The number each week shows: a new week counts up, a repeat shows the number of the week before it.
     * A repeat with nothing before it counts as a new week.
     */
    fun weekNumbers(isRepeat: List<Boolean>): List<Int> {
        var number = 0
        return isRepeat.map { repeat ->
            if (!repeat || number == 0) number++
            number
        }
    }

    /** Empty weeks are dropped. Runs keep their ids, workouts and progress; week, position and labels are renumbered. */
    fun layout(programId: Long, weeks: List<EditWeek>): List<ProgramItem> {
        val kept = weeks.filter { it.runs.isNotEmpty() }
        val numbers = weekNumbers(kept.map { it.isRepeat })
        return kept.flatMapIndexed { w, week ->
            week.runs.mapIndexed { p, run ->
                run.copy(
                    programId = programId,
                    week = w,
                    position = p,
                    displayWeek = numbers[w],
                    isRepeat = week.isRepeat && (w > 0),
                )
            }
        }
    }

    /** Groups items back into weeks, in order. */
    fun weeks(items: List<ProgramItem>): List<EditWeek> =
        items.sortedWith(compareBy({ it.week }, { it.position }))
            .groupBy { it.week }
            .values
            .map { runs -> EditWeek(runs.first().isRepeat, runs) }

    /** Adds [runs] (new, id 0) to the end of week [week], or to a new last week when [week] is null or out of range. */
    fun append(programId: Long, items: List<ProgramItem>, runs: List<ProgramItem>, week: Int?): List<ProgramItem> {
        val current = weeks(items)
        val fresh = runs.map { it.copy(id = 0, doneAt = null, sessionId = null, plannedDate = null) }
        val updated = if (week != null && week in current.indices) {
            current.mapIndexed { i, w -> if (i == week) w.copy(runs = w.runs + fresh) else w }
        } else {
            current + EditWeek(isRepeat = false, runs = fresh)
        }
        return layout(programId, updated)
    }
}
