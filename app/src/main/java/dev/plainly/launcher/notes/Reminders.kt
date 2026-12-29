package dev.plainly.launcher.notes

import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import dev.plainly.launcher.BuiltIn
import dev.plainly.launcher.PlainlyApp
import dev.plainly.launcher.R
import dev.plainly.launcher.clock.ClockReceiver
import dev.plainly.launcher.clock.canRingOnTime
import dev.plainly.launcher.ui.t

/** The notes whose time has come by [now]. */
fun dueReminders(notes: List<Note>, now: Long) = notes.filter { it.deleted == null && it.remind != null && it.remind <= now }

fun nextReminder(notes: List<Note>, now: Long): Long? =
    notes.filter { it.deleted == null }.mapNotNull { it.remind }.filter { it > now }.minOrNull()

/** Reminders for notes. As with alarms nothing runs while they wait: Android holds the next one. */
object Reminders {
    /** Hands Android the next one. */
    fun plan(context: Context, notes: List<Note>, now: Long = System.currentTimeMillis()) {
        val alarms = context.getSystemService(AlarmManager::class.java)
        val wake = PendingIntent.getBroadcast(
            context, 0, Intent(context, ClockReceiver::class.java).setAction(ClockReceiver.REMIND), PendingIntent.FLAG_IMMUTABLE,
        )
        val next = nextReminder(notes, now).takeIf { BuiltIn.NOTES.isOn(context) } ?: return alarms.cancel(wake)
        // Without Android's leave to be exact it may come some minutes late.
        runCatching { check(canRingOnTime(context)); alarms.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next, wake) }
            .onFailure { alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next, wake) }
    }

    /** Shows what is due, also what was missed while the phone was off, and plans the next. Only after the first unlock. */
    fun refresh(context: Context, now: Long = System.currentTimeMillis()) {
        val state = (context.applicationContext as PlainlyApp).state
        val due = dueReminders(state.notes, now)
        if (due.isEmpty() || !BuiltIn.NOTES.isOn(context)) return plan(context, state.notes, now)
        due.forEach { show(context, it) }
        state.changeNotes(state.notes.map { if (it in due) it.copy(remind = null) else it })
        state.flushNotes()
    }

    private fun show(context: Context, note: Note) {
        val notices = context.getSystemService(NotificationManager::class.java)
        notices.createNotificationChannel(NotificationChannel("reminders", t("Note reminders"), NotificationManager.IMPORTANCE_HIGH))
        val open = PendingIntent.getActivity(
            context, note.id.hashCode(), NotesActivity.open(context, note.id), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        notices.notify(
            "note ${note.id}", 1,
            Notification.Builder(context, "reminders").setSmallIcon(R.drawable.ic_timer_status).setCategory(Notification.CATEGORY_REMINDER)
                .setContentTitle(if (note.locked) t("Locked note") else note.title)
                .setContentText(if (note.locked || note.preview.isEmpty()) t("Reminder") else note.preview)
                .setAutoCancel(true).setContentIntent(open).build(),
        )
    }
}
