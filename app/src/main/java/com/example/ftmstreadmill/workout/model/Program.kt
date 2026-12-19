package com.example.ftmstreadmill.workout.model

import java.time.DayOfWeek
import java.time.LocalDate

/** Only one program is [ACTIVE] at a time; it drives the Today card and reminders. */
enum class ProgramStatus { ACTIVE, PAUSED, FINISHED }

/** The weekdays a program runs on, as a bitmask: bit 0 is Monday, bit 6 is Sunday ([DayOfWeek] order). */
@JvmInline
value class RunDays(val mask: Int) {
    operator fun contains(day: DayOfWeek): Boolean = mask and bit(day) != 0

    val days: List<DayOfWeek> get() = DayOfWeek.entries.filter { it in this }

    val count: Int get() = Integer.bitCount(mask and ALL)

    val isEmpty: Boolean get() = mask and ALL == 0

    fun toggle(day: DayOfWeek): RunDays = RunDays(mask xor bit(day))

    /** True when two run days fall on consecutive days, which leaves no rest day between those runs. */
    val hasBackToBack: Boolean get() = days.any { it.plus(1) in this }

    companion object {
        private const val ALL = 0b111_1111
        private fun bit(day: DayOfWeek) = 1 shl (day.value - 1)

        val NONE = RunDays(0)

        fun of(days: Iterable<DayOfWeek>): RunDays = RunDays(days.fold(0) { acc, d -> acc or bit(d) })

        fun of(vararg days: DayOfWeek): RunDays = of(days.asIterable())
    }
}

/**
 * One run of a program. [week] and [position] order the runs; [displayWeek] is the week number shown to the user,
 * which stays put when a week is repeated ([isRepeat] marks the copy, shown as "Week 5 again").
 */
data class ProgramItem(
    val id: Long,
    val programId: Long,
    val week: Int,
    val position: Int,
    val displayWeek: Int,
    val isRepeat: Boolean,
    /** A copy of the workout, so editing or deleting the library workout never changes the program. */
    val workout: Workout,
    val sourceWorkoutId: Long?,
    val plannedDate: LocalDate?,
    /** Wall time the run was done; null while it isn't. */
    val doneAt: Long?,
    val sessionId: Long?,
    /** Shown after this run is done, e.g. the first run without a walk break. */
    val milestone: String?,
) {
    val done: Boolean get() = doneAt != null
}

data class Program(
    val id: Long,
    val name: String,
    val goal: String?,
    /** Set when the program was started from a bundled preset, e.g. "couch_to_5k". */
    val presetId: String?,
    val status: ProgramStatus,
    val runDays: RunDays,
    /** Minutes after midnight for the run-day reminder; null means no reminder. */
    val reminderMinute: Int?,
    val createdAt: Long,
    val updatedAt: Long,
    /** In run order. */
    val items: List<ProgramItem>,
) {
    /** Runs grouped by week, in order. */
    val weeks: List<List<ProgramItem>> get() = items.groupBy { it.week }.toSortedMap().values.toList()

    val isScheduled: Boolean get() = !runDays.isEmpty
}

/** Where a program stands on a given day. */
data class ProgramProgress(
    val done: Int,
    val total: Int,
    /** The first run not yet done: the one to run next, whatever its date. */
    val next: ProgramItem?,
    /** 0-based index into [Program.weeks] of [next], or of the last week when finished. */
    val currentWeek: Int,
    val weekCount: Int,
    /** The next run's planned date has passed. */
    val isBehind: Boolean,
) {
    val isFinished: Boolean get() = next == null && total > 0
}
