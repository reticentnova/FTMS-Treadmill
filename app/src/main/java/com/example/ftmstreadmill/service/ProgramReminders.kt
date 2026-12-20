package com.example.ftmstreadmill.service

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.ftmstreadmill.MainActivity
import com.example.ftmstreadmill.R
import com.example.ftmstreadmill.data.ProgramRepository
import com.example.ftmstreadmill.data.SettingsRepository
import com.example.ftmstreadmill.di.ApplicationScope
import com.example.ftmstreadmill.ui.programs.runNameFor
import com.example.ftmstreadmill.workout.Clock
import com.example.ftmstreadmill.workout.ProgramReminderPlan
import com.example.ftmstreadmill.workout.ReminderKind
import com.example.ftmstreadmill.workout.model.WorkoutPlan
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.TextStyle
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Run-day reminders for the active program. One alarm is set at a time, for the reminder [ProgramReminderPlan]
 * picks; it is set again whenever programs or settings change, at app start, after a reboot or clock change, and
 * after each reminder is sent. Alarms use a window rather than an exact time, so no special permission is needed.
 */
@Singleton
class ProgramReminders @Inject constructor(
    @ApplicationContext private val context: Context,
    private val programs: ProgramRepository,
    private val settings: SettingsRepository,
    private val clock: Clock,
    @ApplicationScope private val scope: CoroutineScope,
) {
    private val alarms = context.getSystemService(AlarmManager::class.java)
    private val mutex = Mutex()

    /** Keeps the alarm in step with programs and settings for as long as the process lives. */
    fun start() {
        createChannel()
        scope.launch {
            combine(programs.programs, settings.settings) { list, s -> list to s.programReminders }
                .collect { (list, enabled) -> schedule(list, enabled) }
        }
    }

    /** Sets the alarm for the next reminder, or cancels it when there is none. */
    suspend fun schedule() = schedule(programs.programs.first(), settings.settings.first().programReminders)

    private suspend fun schedule(list: List<com.example.ftmstreadmill.workout.model.Program>, enabled: Boolean) = mutex.withLock {
        val reminder = ProgramReminderPlan.next(list, clock.wallMs(), ZoneId.systemDefault(), enabled)
        val intent = alarmIntent(ACTION_FIRE, REQUEST_ALARM, reminder?.programId, reminder?.itemId, reminder?.kind)
        if (reminder == null) alarms.cancel(intent)
        else alarms.setWindow(AlarmManager.RTC_WAKEUP, reminder.atMs, WINDOW_MS, intent)

        // A posted reminder whose run is done, or no longer next, is out of date.
        val posted = postedItem()
        if (posted != null && !ProgramReminderPlan.stillDue(list, posted.first, posted.second, enabled)) {
            NotificationManagerCompat.from(context).cancel(NOTIFICATION_ID)
        }
    }

    /** Posts the reminder if its run is still next and not done. [snoozed] reminders have no snooze action. */
    suspend fun post(programId: Long, itemId: Long, kind: ReminderKind, snoozed: Boolean) {
        val list = programs.programs.first()
        val enabled = settings.settings.first().programReminders
        if (!ProgramReminderPlan.stillDue(list, programId, itemId, enabled)) return
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return
        val item = list.first { it.id == programId }.items.first { it.id == itemId }
        val res = context.resources
        val name = runNameFor(res, item)
        val minutes = runCatching { WorkoutPlan.of(item.workout) }.getOrNull()?.let { res.getString(R.string.program_minutes, (it.totalSec + 30) / 60) }
        val (title, text) = when (kind) {
            ReminderKind.TODAY -> res.getString(R.string.reminder_today_title, name) to
                listOfNotNull(minutes, item.workout.description).joinToString(". ")
            ReminderKind.WAITING -> {
                val day = (item.plannedDate ?: LocalDate.now()).dayOfWeek.getDisplayName(TextStyle.FULL, Locale.getDefault())
                res.getString(R.string.reminder_waiting_title, day) to
                    res.getString(R.string.reminder_waiting_body, listOfNotNull(name, minutes).joinToString(", "))
            }
        }
        val open = PendingIntent.getActivity(
            context, REQUEST_OPEN,
            Intent(context, MainActivity::class.java)
                .setAction(MainActivity.ACTION_OPEN_TODAY)
                .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val builder = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_treadmill)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setContentIntent(open)
            .setAutoCancel(true)
            .addExtras(Bundle().apply { putLong(EXTRA_PROGRAM, programId); putLong(EXTRA_ITEM, itemId) })
            .addAction(0, res.getString(R.string.reminder_open), open)
        if (!snoozed) {
            builder.addAction(0, res.getString(R.string.reminder_snooze), alarmIntent(ACTION_SNOOZE, REQUEST_SNOOZE, programId, itemId, kind))
        }
        NotificationManagerCompat.from(context).notify(NOTIFICATION_ID, builder.build())
    }

    /** Remind me in an hour: clears the reminder and sends it again once, an hour from now. */
    fun snooze(programId: Long, itemId: Long, kind: ReminderKind) {
        NotificationManagerCompat.from(context).cancel(NOTIFICATION_ID)
        alarms.setWindow(
            AlarmManager.RTC_WAKEUP,
            clock.wallMs() + SNOOZE_MS,
            WINDOW_MS,
            alarmIntent(ACTION_SNOOZED_FIRE, REQUEST_SNOOZED_ALARM, programId, itemId, kind),
        )
    }

    private fun postedItem(): Pair<Long, Long>? {
        val manager = context.getSystemService(NotificationManager::class.java)
        val posted = manager.activeNotifications.firstOrNull { it.id == NOTIFICATION_ID } ?: return null
        val extras = posted.notification.extras
        return extras.getLong(EXTRA_PROGRAM) to extras.getLong(EXTRA_ITEM)
    }

    private fun alarmIntent(action: String, request: Int, programId: Long?, itemId: Long?, kind: ReminderKind?): PendingIntent =
        PendingIntent.getBroadcast(
            context, request,
            Intent(context, ProgramReminderReceiver::class.java).setAction(action).apply {
                programId?.let { putExtra(EXTRA_PROGRAM, it) }
                itemId?.let { putExtra(EXTRA_ITEM, it) }
                kind?.let { putExtra(EXTRA_KIND, it.name) }
            },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

    private fun createChannel() {
        val channel = NotificationChannel(
            CHANNEL_ID,
            context.getString(R.string.reminder_channel_name),
            NotificationManager.IMPORTANCE_DEFAULT,
        ).apply { description = context.getString(R.string.reminder_channel_description) }
        context.getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
    }

    companion object {
        const val CHANNEL_ID = "program_reminders"
        const val ACTION_FIRE = "com.example.ftmstreadmill.REMINDER"
        const val ACTION_SNOOZE = "com.example.ftmstreadmill.REMINDER_SNOOZE"
        const val ACTION_SNOOZED_FIRE = "com.example.ftmstreadmill.REMINDER_SNOOZED"
        const val EXTRA_PROGRAM = "program"
        const val EXTRA_ITEM = "item"
        const val EXTRA_KIND = "kind"
        private const val NOTIFICATION_ID = 2001
        private const val REQUEST_ALARM = 1
        private const val REQUEST_SNOOZE = 2
        private const val REQUEST_SNOOZED_ALARM = 3
        private const val REQUEST_OPEN = 4
        private const val WINDOW_MS = 5 * 60_000L
        private const val SNOOZE_MS = 60 * 60_000L
    }
}
