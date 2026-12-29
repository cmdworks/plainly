package dev.plainly.launcher.clock

import dev.plainly.launcher.ui.t
import dev.plainly.launcher.habits.Habits
import dev.plainly.launcher.notes.Reminders
import android.annotation.SuppressLint
import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.UserManager
import android.text.format.DateFormat
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import dev.plainly.launcher.BuiltIn
import dev.plainly.launcher.R
import dev.plainly.launcher.timer.TimerActivity
import dev.plainly.launcher.timer.Timers
import kotlinx.serialization.json.Json
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.util.Date

private val json = Json { ignoreUnknownKeys = true }

/** Kept where Android can read it before the phone is first unlocked, so an alarm rings after a restart in the night. */
private fun store(context: Context) =
    context.createDeviceProtectedStorageContext().getSharedPreferences("alarms", Context.MODE_PRIVATE)

/** On disk at once: whatever reads it next may be a fresh process. */
@SuppressLint("ApplySharedPref")
private fun Context.save(key: String, value: String?) {
    store(this).edit().putString(key, value).commit()
}

fun canRingOnTime(context: Context) =
    Build.VERSION.SDK_INT < 31 || context.getSystemService(AlarmManager::class.java).canScheduleExactAlarms()

fun clockTime(context: Context, at: Instant): String = DateFormat.getTimeFormat(context).format(Date.from(at))

internal fun openClock(context: Context, tab: String): PendingIntent = PendingIntent.getActivity(
    context, tab.hashCode(), Intent(context, TimerActivity::class.java).putExtra(TimerActivity.TAB, tab),
    PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
)

/** The alarms. Nothing runs while they wait: Android holds the next one and starts Plainly for it. */
object Alarms {
    private const val MISSED = 20
    private val LATE = Duration.ofMinutes(10)

    private var shown by mutableStateOf<List<Alarm>?>(null)

    fun list(context: Context): List<Alarm> = shown ?: store(context).getString("alarms", null)
        ?.let { runCatching { json.decodeFromString<List<Alarm>>(it) }.getOrNull() }.orEmpty().also { shown = it }

    fun next(context: Context, now: Instant = Instant.now()) = nextRing(list(context), now, ZoneId.systemDefault())

    fun set(context: Context, alarms: List<Alarm>, now: Instant = Instant.now()) {
        // A backup is only a file; a wrong time in it must not stop the others.
        val kept = alarms.filter { it.hour in 0..23 && it.minute in 0..59 && it.days.all { day -> day in 1..7 } }
        shown = kept
        context.save("alarms", json.encodeToString(kept))
        plan(context, now)
    }

    fun put(context: Context, alarm: Alarm) {
        val all = list(context)
        set(context, if (all.any { it.id == alarm.id }) all.map { if (it.id == alarm.id) alarm else it } else all + alarm)
    }

    fun remove(context: Context, id: Int) = set(context, list(context).filter { it.id != id })

    fun newId(context: Context) = (list(context).maxOfOrNull { it.id } ?: 0) + 1

    fun switch(context: Context, alarm: Alarm, on: Boolean) = put(context, alarm.copy(on = on, snoozed = null, skipped = null))

    /** Hands Android the next one. */
    private fun plan(context: Context, now: Instant) {
        val alarms = context.getSystemService(AlarmManager::class.java)
        val ring = PendingIntent.getBroadcast(
            context, 0, Intent(context, ClockReceiver::class.java).setAction(ClockReceiver.RING), PendingIntent.FLAG_IMMUTABLE,
        )
        val next = if (BuiltIn.TIMER.isOn(context)) next(context, now) else null
        context.save("planned", next?.toEpochMilli()?.toString())
        if (next == null) return alarms.cancel(ring)
        val at = next.toEpochMilli()
        // Without Android's leave to be exact it may come some minutes late, which is still better than never.
        runCatching { alarms.setAlarmClock(AlarmManager.AlarmClockInfo(at, openClock(context, "ALARM")), ring) }
            .onFailure { alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, ring) }
    }

    /** Rings what was due, says what was missed while the phone was off, and plans the next. */
    fun refresh(context: Context, now: Instant = Instant.now()) {
        val planned = store(context).getString("planned", null)?.toLongOrNull()?.let(Instant::ofEpochMilli)
        if (planned == null || planned.isAfter(now)) return plan(context, now)
        val zone = ZoneId.systemDefault()
        val due = dueAt(list(context), planned, zone)
        set(context, list(context).map { if (it in due) it.rung(planned, zone) else it }, now)
        if (due.isEmpty() || !BuiltIn.TIMER.isOn(context)) return
        if (Duration.between(planned, now) <= LATE) Ringer.start(context, due.map { it.id })
        else missed(context, due, planned)
    }

    fun snooze(context: Context, ids: Collection<Int>, now: Instant = Instant.now()) = set(
        context, list(context).map { if (it.id in ids) it.copy(snoozed = now.plusSeconds(it.snooze * 60L).toEpochMilli()) else it }, now,
    )

    internal fun missed(context: Context, alarms: List<Alarm>, at: Instant) {
        val notices = context.getSystemService(NotificationManager::class.java)
        notices.createNotificationChannel(NotificationChannel("missed", t("Missed alarms"), NotificationManager.IMPORTANCE_DEFAULT))
        notices.notify(
            MISSED,
            Notification.Builder(context, "missed").setSmallIcon(R.drawable.ic_timer_status).setContentTitle(t("Missed alarm"))
                .setContentText(listOfNotNull(clockTime(context, at), alarms.firstOrNull { it.label.isNotBlank() }?.label).joinToString(", "))
                .setAutoCancel(true).setContentIntent(openClock(context, "ALARM")).build(),
        )
    }
}

/** Bedtime. It only wakes the phone at the two ends of the night. */
object Nights {
    private const val REMINDER = 21
    private var shown by mutableStateOf<Bedtime?>(null)

    /** Plainly is dark now, whatever its theme. */
    var dark by mutableStateOf(false)
        private set

    fun bedtime(context: Context): Bedtime = shown ?: (store(context).getString("bedtime", null)
        ?.let { runCatching { json.decodeFromString<Bedtime>(it) }.getOrNull() } ?: Bedtime()).also { shown = it }

    fun set(context: Context, bedtime: Bedtime) {
        if (bedtime.hour !in 0..23 || bedtime.minute !in 0..59 || bedtime.wakeHour !in 0..23 || bedtime.wakeMinute !in 0..59) return
        shown = bedtime
        context.save("bedtime", json.encodeToString(bedtime))
        refresh(context)
    }

    fun mayQuiet(context: Context) = context.getSystemService(NotificationManager::class.java).isNotificationPolicyAccessGranted

    fun look(context: Context) {
        val bedtime = bedtime(context)
        dark = bedtime.dark && BuiltIn.TIMER.isOn(context) && bedtime.nightAt(Instant.now(), ZoneId.systemDefault()) != null
    }

    /** Makes the phone match the hour. [remind] is true when Android woke us for the start or end of the night. */
    fun refresh(context: Context, remind: Boolean = false, now: Instant = Instant.now()) {
        val zone = ZoneId.systemDefault()
        val bedtime = bedtime(context).let { it.copy(on = it.on && BuiltIn.TIMER.isOn(context)) }
        val night = bedtime.nightAt(now, zone)
        dark = night != null && bedtime.dark
        quiet(context, night.takeIf { bedtime.quiet })
        if (remind && night != null && Duration.between(night, now) < Duration.ofMinutes(20)) remind(context, now)

        val alarms = context.getSystemService(AlarmManager::class.java)
        val edge = PendingIntent.getBroadcast(
            context, 0, Intent(context, ClockReceiver::class.java).setAction(ClockReceiver.NIGHT), PendingIntent.FLAG_IMMUTABLE,
        )
        val next = bedtime.nextEdge(now, zone)
        if (next == null) alarms.cancel(edge) else alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next.toEpochMilli(), edge)
    }

    /** Once a night: someone who turns Do Not Disturb off again means it. Only ends what it began. */
    private fun quiet(context: Context, night: Instant?) {
        val notices = context.getSystemService(NotificationManager::class.java)
        val since = store(context).getString("quiet", null)
        if (!notices.isNotificationPolicyAccessGranted || night?.toEpochMilli()?.toString() == since) return
        if (night == null) {
            notices.setInterruptionFilter(NotificationManager.INTERRUPTION_FILTER_ALL)
            return context.save("quiet", null)
        }
        // Already on by someone's own choice: leave it, and leave it on in the morning.
        if (notices.currentInterruptionFilter != NotificationManager.INTERRUPTION_FILTER_ALL) return
        // The phone's own exceptions stay, such as calls from family, unless they would silence alarms.
        val alarmsRing = notices.notificationPolicy.priorityCategories and NotificationManager.Policy.PRIORITY_CATEGORY_ALARMS != 0
        notices.setInterruptionFilter(
            if (alarmsRing) NotificationManager.INTERRUPTION_FILTER_PRIORITY else NotificationManager.INTERRUPTION_FILTER_ALARMS,
        )
        context.save("quiet", night.toEpochMilli().toString())
    }

    private fun remind(context: Context, now: Instant) {
        val notices = context.getSystemService(NotificationManager::class.java)
        notices.createNotificationChannel(NotificationChannel("bedtime", t("Bedtime"), NotificationManager.IMPORTANCE_DEFAULT))
        val alarm = Alarms.next(context, now)?.takeIf { Duration.between(now, it) < Duration.ofHours(24) }
        notices.notify(
            REMINDER,
            Notification.Builder(context, "bedtime").setSmallIcon(R.drawable.ic_timer_status).setContentTitle(t("Time for bed"))
                .setContentText(alarm?.let { t("Alarm at %s, %s", clockTime(context, it), untilLabel(Duration.between(now, it))) } ?: t("No alarm is set"))
                .setAutoCancel(true).setTimeoutAfter(2 * 3_600_000L).setContentIntent(openClock(context, "ALARM")).build(),
        )
    }
}

/** Woken by Android for an alarm, for bedtime, and when something made it forget them or changed the time. */
class ClockReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        // Someone who had the Timer on before there was a night clock.
        if (intent.action == Intent.ACTION_MY_PACKAGE_REPLACED && BuiltIn.TIMER.isOn(context)) BuiltIn.TIMER.set(context, true)
        Alarms.refresh(context)
        Nights.refresh(context, remind = intent.action == NIGHT)
        // Timers and notes are kept where Android reads only after the first unlock.
        if (intent.action == RING || intent.action == NIGHT || !context.getSystemService(UserManager::class.java).isUserUnlocked) return
        Reminders.refresh(context)
        Habits.refresh(context)
        if (intent.action != REMIND && intent.action != HABIT) Timers.refresh(context)
    }

    companion object {
        const val RING = "alarm"
        const val NIGHT = "night"
        const val REMIND = "remind"
        const val HABIT = "habit"
    }
}
