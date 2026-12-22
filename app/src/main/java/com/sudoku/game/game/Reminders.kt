package com.sudoku.game.game

import android.Manifest
import android.annotation.SuppressLint
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.sudoku.game.MainActivity
import com.sudoku.game.R
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId

enum class Reminder { DAILY, STREAK }

/** What a reminder should say on [today], or null when there is nothing worth interrupting for. */
fun reminderText(kind: Reminder, history: List<Completion>, today: Long): String? = when (kind) {
    Reminder.DAILY ->
        if (today in completedDailies(history)) null
        else "Today's ${dailyDifficulty(today).label} challenge is ready."
    Reminder.STREAK -> {
        val streak = dayStreak(history, today).current
        if (streak == 0 || today in streakDays(history)) null
        else "Finish a puzzle today to keep your ${if (streak == 1) "1-day" else "$streak-day"} streak."
    }
}

/** The next time it is [minutes] after midnight, strictly after [now]. */
fun nextReminder(now: LocalDateTime, minutes: Int): LocalDateTime {
    val time = LocalTime.of(minutes / 60, minutes % 60)
    val today = now.toLocalDate().atTime(time)
    return if (today > now) today else now.toLocalDate().plusDays(1).atTime(time)
}

object Reminders {
    private const val CHANNEL = "reminders"

    fun canNotify(context: Context): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    /** Sets or cancels both alarms. They are inexact, so they need no special permission. */
    fun schedule(context: Context, settings: Settings) {
        set(context, Reminder.DAILY, settings.dailyReminder, settings.dailyReminderAt)
        set(context, Reminder.STREAK, settings.streakReminder, settings.streakReminderAt)
    }

    private fun set(context: Context, kind: Reminder, on: Boolean, minutes: Int) {
        val alarms = context.getSystemService(AlarmManager::class.java)
        val intent = PendingIntent.getBroadcast(
            context, kind.ordinal, Intent(context, ReminderReceiver::class.java).setAction(kind.name),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        if (!on) return alarms.cancel(intent)
        val at = nextReminder(LocalDateTime.now(), minutes).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, intent) // at most an hour late
        } else {
            // Older versions may delay that call by most of the time left until the alarm, so give a limit.
            alarms.setWindow(AlarmManager.RTC_WAKEUP, at, 15 * 60_000L, intent)
        }
    }

    @SuppressLint("MissingPermission") // checked by canNotify
    fun show(context: Context, kind: Reminder, text: String) {
        if (!canNotify(context)) return
        context.getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(CHANNEL, "Reminders", NotificationManager.IMPORTANCE_DEFAULT),
        )
        val open = PendingIntent.getActivity(
            context, 0, Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP), PendingIntent.FLAG_IMMUTABLE,
        )
        NotificationManagerCompat.from(context).notify(
            kind.ordinal,
            NotificationCompat.Builder(context, CHANNEL)
                .setSmallIcon(R.drawable.ic_notification)
                .setContentTitle(if (kind == Reminder.DAILY) "Daily challenge" else "Keep your streak")
                .setContentText(text)
                .setContentIntent(open)
                .setAutoCancel(true)
                .build(),
        )
    }
}

/** Shows a due reminder and sets the next one. Also restores alarms after a restart, an update or a clock change. */
class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val settings = GameStore(context).settings()
        val kind = Reminder.entries.find { it.name == intent.action }
        val wanted = when (kind) {
            Reminder.DAILY -> settings.dailyReminder
            Reminder.STREAK -> settings.streakReminder
            null -> false
        }
        if (kind != null && wanted) {
            val history = HistoryDb(context).use { it.all() }
            reminderText(kind, history, LocalDate.now().toEpochDay())?.let { Reminders.show(context, kind, it) }
        }
        Reminders.schedule(context, settings)
    }
}
