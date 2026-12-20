package com.example.ftmstreadmill.workout

import com.example.ftmstreadmill.workout.model.Program
import com.example.ftmstreadmill.workout.model.ProgramStatus
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

enum class ReminderKind {
    /** The run is planned for today. */
    TODAY,

    /** The run's day passed without it; sent once, the day after. */
    WAITING,
}

/** One reminder to send at [atMs]. [runDate] is the run's planned day. */
data class ProgramReminder(
    val programId: Long,
    val itemId: Long,
    val kind: ReminderKind,
    val runDate: LocalDate,
    val atMs: Long,
)

/** Picks the next run-day reminder. Pure, so it can be tested without alarms or a database. */
object ProgramReminderPlan {

    /**
     * The next reminder strictly after [nowMs]: for the active program's next run, at its reminder time on its
     * planned day, or once the day after if that time has passed. Null when reminders are off, there's no active
     * program, it has no reminder time, or its next run has no date. A run already done never gets one.
     */
    fun next(programs: List<Program>, nowMs: Long, zone: ZoneId, enabled: Boolean = true): ProgramReminder? {
        if (!enabled) return null
        val program = programs.firstOrNull { it.status == ProgramStatus.ACTIVE } ?: return null
        val minute = program.reminderMinute ?: return null
        val next = ProgramScheduler.progress(program.items, date0(nowMs, zone)).next ?: return null
        val date = next.plannedDate ?: return null
        val time = LocalTime.of(minute / 60, minute % 60)
        fun at(day: LocalDate) = day.atTime(time).atZone(zone).toInstant().toEpochMilli()

        val today = at(date)
        if (today > nowMs) return ProgramReminder(program.id, next.id, ReminderKind.TODAY, date, today)
        val waiting = at(date.plusDays(1))
        if (waiting > nowMs) return ProgramReminder(program.id, next.id, ReminderKind.WAITING, date, waiting)
        return null
    }

    private fun date0(nowMs: Long, zone: ZoneId) = java.time.Instant.ofEpochMilli(nowMs).atZone(zone).toLocalDate()

    /** True when a reminder for [itemId] is still worth sending: its run is still the next one and not done. */
    fun stillDue(programs: List<Program>, programId: Long, itemId: Long, enabled: Boolean = true): Boolean {
        if (!enabled) return false
        val program = programs.firstOrNull { it.id == programId && it.status == ProgramStatus.ACTIVE } ?: return false
        if (program.reminderMinute == null) return false
        val next = ProgramScheduler.progress(program.items, LocalDate.MIN).next ?: return false
        return next.id == itemId
    }
}
