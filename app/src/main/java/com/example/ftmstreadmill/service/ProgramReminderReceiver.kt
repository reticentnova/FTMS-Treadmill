package com.example.ftmstreadmill.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.example.ftmstreadmill.di.ApplicationScope
import com.example.ftmstreadmill.workout.ReminderKind
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import javax.inject.Inject

/** Program reminder alarms, Remind me in an hour, and the system events that mean alarms must be set again. */
@AndroidEntryPoint
class ProgramReminderReceiver : BroadcastReceiver() {

    @Inject lateinit var reminders: ProgramReminders

    @Inject @ApplicationScope lateinit var scope: CoroutineScope

    override fun onReceive(context: Context, intent: Intent) {
        val pending = goAsync()
        scope.launch {
            try {
                handle(intent)
            } finally {
                pending.finish()
            }
        }
    }

    private suspend fun handle(intent: Intent) {
        val programId = intent.getLongExtra(ProgramReminders.EXTRA_PROGRAM, 0)
        val itemId = intent.getLongExtra(ProgramReminders.EXTRA_ITEM, 0)
        val kind = intent.getStringExtra(ProgramReminders.EXTRA_KIND)?.let { name -> ReminderKind.entries.firstOrNull { it.name == name } }
        when (intent.action) {
            ProgramReminders.ACTION_FIRE -> {
                if (kind != null) reminders.post(programId, itemId, kind, snoozed = false)
                reminders.schedule()
            }
            ProgramReminders.ACTION_SNOOZE -> if (kind != null) reminders.snooze(programId, itemId, kind)
            ProgramReminders.ACTION_SNOOZED_FIRE -> if (kind != null) reminders.post(programId, itemId, kind, snoozed = true)
            // Boot, clock and time zone changes: FtmsApp also schedules on start, but set it here in case.
            Intent.ACTION_BOOT_COMPLETED, Intent.ACTION_TIME_CHANGED, Intent.ACTION_TIMEZONE_CHANGED -> reminders.schedule()
        }
    }
}
