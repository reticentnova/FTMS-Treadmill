package com.example.ftmstreadmill.workout

import com.example.ftmstreadmill.workout.model.ProgramItem
import com.example.ftmstreadmill.workout.model.ProgramProgress
import com.example.ftmstreadmill.workout.model.RunDays
import java.time.LocalDate

/**
 * Pure scheduling rules for programs. Order beats dates: the next run is always the first one not done. Dates are
 * assigned only when something changes, and each run lands on the next run day after the previous run, so the
 * chosen run days decide how much rest there is.
 */
object ProgramScheduler {

    private val order = compareBy<ProgramItem>({ it.week }, { it.position })

    /**
     * Gives every run that isn't done a date, in order, starting from [from]. The first one lands on [startWith]
     * exactly when given, otherwise on the first run day on or after [from]; each later one on the first run day
     * after the one before. Done runs keep their dates. With no run days, runs that aren't done get no date.
     */
    fun reflow(items: List<ProgramItem>, runDays: RunDays, from: LocalDate, startWith: LocalDate? = null): List<ProgramItem> {
        val sorted = items.sortedWith(order)
        if (runDays.isEmpty) return sorted.map { if (it.done) it else it.copy(plannedDate = null) }
        var previous: LocalDate? = null
        var first = true
        return sorted.map { item ->
            if (item.done) return@map item
            val date = when {
                first && startWith != null -> startWith
                first -> nextRunDay(runDays, from)
                else -> nextRunDay(runDays, previous!!.plusDays(1))
            }
            first = false
            previous = date
            item.copy(plannedDate = date)
        }
    }

    /** The first day a run can move to: today, or the day after the run before it that isn't done, since runs go in order. */
    fun earliestMove(items: List<ProgramItem>, itemId: Long, today: LocalDate): LocalDate {
        val before = items.sortedWith(order).takeWhile { it.id != itemId }.lastOrNull { !it.done }?.plannedDate
        return before?.plusDays(1)?.takeIf { it > today } ?: today
    }

    /** Moves one run to [to]; the runs after it that aren't done follow on the run days after it. */
    fun move(items: List<ProgramItem>, itemId: Long, to: LocalDate, runDays: RunDays): List<ProgramItem> {
        val sorted = items.sortedWith(order)
        val index = sorted.indexOfFirst { it.id == itemId }
        require(index >= 0) { "No run $itemId in this program" }
        val before = sorted.take(index)
        val after = reflow(sorted.drop(index), runDays, to, startWith = to)
        return before + after
    }

    /**
     * Inserts a copy of week [week] right after it and moves the later weeks down one. Copies aren't done, have no
     * milestone, and show the same week number marked as a repeat. Returns the new list with dates reflowed from
     * [from]. Copies have id 0 so the caller inserts them.
     */
    fun repeatWeek(items: List<ProgramItem>, week: Int, runDays: RunDays, from: LocalDate): List<ProgramItem> {
        val sorted = items.sortedWith(order)
        val source = sorted.filter { it.week == week }
        require(source.isNotEmpty()) { "No week $week in this program" }
        val shifted = sorted.map { if (it.week > week) it.copy(week = it.week + 1) else it }
        val copies = source.map {
            it.copy(id = 0, week = week + 1, isRepeat = true, plannedDate = null, doneAt = null, sessionId = null, milestone = null)
        }
        return reflowKeepingAhead(shifted + copies, runDays, from)
    }

    /**
     * Reflows from [from], but never pulls the next run earlier than the date it already has: used after a change
     * that shouldn't move the next run forward, such as repeating a week.
     */
    fun reflowKeepingAhead(items: List<ProgramItem>, runDays: RunDays, from: LocalDate): List<ProgramItem> {
        val next = items.sortedWith(order).firstOrNull { !it.done }
        val keep = next?.plannedDate?.takeIf { it >= from && it.dayOfWeek in runDays }
        return reflow(items, runDays, from, startWith = keep)
    }

    /**
     * For making a program active: with no run done and the first run's date already passed, plans it again from
     * [today], so a program that waited before it was started isn't behind on day one. Otherwise changes nothing.
     */
    fun replanUnstarted(items: List<ProgramItem>, runDays: RunDays, today: LocalDate): List<ProgramItem> {
        val first = items.sortedWith(order).firstOrNull()?.plannedDate
        return if (items.none { it.done } && first != null && first < today) reflow(items, runDays, today) else items
    }

    fun progress(items: List<ProgramItem>, today: LocalDate): ProgramProgress {
        val sorted = items.sortedWith(order)
        val next = sorted.firstOrNull { !it.done }
        val weeks = sorted.map { it.week }.distinct()
        val currentWeek = if (next != null) weeks.indexOf(next.week) else (weeks.size - 1).coerceAtLeast(0)
        return ProgramProgress(
            done = sorted.count { it.done },
            total = sorted.size,
            next = next,
            currentWeek = currentWeek,
            weekCount = weeks.size,
            isBehind = next?.plannedDate?.let { it < today } == true,
        )
    }

    /** The first run day on or after [date]. [runDays] must not be empty. */
    fun nextRunDay(runDays: RunDays, date: LocalDate): LocalDate {
        require(!runDays.isEmpty) { "No run days" }
        var d = date
        while (d.dayOfWeek !in runDays) d = d.plusDays(1)
        return d
    }
}
