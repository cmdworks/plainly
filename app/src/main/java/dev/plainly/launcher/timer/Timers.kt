package dev.plainly.launcher.timer

import dev.plainly.launcher.ui.t
import android.annotation.SuppressLint
import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.os.SystemClock
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import dev.plainly.launcher.R
import dev.plainly.launcher.clock.openClock
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** Digits as typed, filling seconds first: "130" is 1 minute 30. */
fun typedTime(digits: String): Long {
    val all = digits.padStart(6, '0')
    return (all.substring(0, 2).toLong() * 3600 + all.substring(2, 4).toLong() * 60 + all.substring(4).toLong()) * 1000
}

fun typedLabel(digits: String) = digits.padStart(6, '0').let { "${it.take(2)}h ${it.substring(2, 4)}m ${it.drop(4)}s" }

/** Times are by the wall clock, so that Android's alarm can use them. */
@Serializable
data class Countdown(
    val total: Long = 0, val end: Long? = null, val kept: Long = 0, val ringing: Boolean = false,
    val id: Int = 1, val name: String = "",
) {
    val running get() = end != null
    fun left(now: Long) = if (end == null) kept else (end - now).coerceIn(0, maxOf(total, kept))
    fun start(length: Long, now: Long) = copy(total = length, end = now + length, kept = length, ringing = false)
    fun pause(now: Long) = copy(end = null, kept = left(now))
    fun resume(now: Long) = copy(end = now + kept)
    fun longer(by: Long) = copy(total = total + by, end = end?.plus(by), kept = kept + by)
}

/** Times count from when the phone was switched on, so changing the clock doesn't matter. */
@Serializable
data class Stopwatch(val since: Long? = null, val before: Long = 0, val laps: List<Long> = emptyList()) {
    fun passed(now: Long) = before + if (since == null) 0 else now - since
    fun start(now: Long) = copy(since = now)
    fun stop(now: Long) = copy(since = null, before = passed(now))
    /** [laps] holds the total time at each lap. */
    fun lap(now: Long) = copy(laps = laps + passed(now))
    fun afterRestart(now: Long) = if (since != null && since > now) copy(since = null) else this
}

/**
 * The timers and stopwatch. Nothing runs while they do: the alarm belongs to Android, and the
 * notification counts by itself.
 */
object Timers {
    private var shownTimers by mutableStateOf<List<Countdown>?>(null)
    private var shownStopwatch by mutableStateOf<Stopwatch?>(null)

    private fun store(context: Context) = context.getSharedPreferences("timer", Context.MODE_PRIVATE)

    private inline fun <reified T> read(context: Context, key: String): T? =
        store(context).getString(key, null)?.let { runCatching { Json.decodeFromString<T>(it) }.getOrNull() }

    fun list(context: Context): List<Countdown> = shownTimers ?: (
        read<List<Countdown>>(context, "timers")
            // Before 0.12 there was one.
            ?: listOfNotNull(read<Countdown>(context, "countdown")?.takeIf { it.total > 0 })
        ).also { shownTimers = it }

    /** The lengths used last, the newest first. */
    fun lengths(context: Context): List<Long> = read<List<Long>>(context, "lengths").orEmpty()

    fun stopwatch(context: Context): Stopwatch = shownStopwatch ?: (read<Stopwatch>(context, "stopwatch") ?: Stopwatch())
        .afterRestart(SystemClock.elapsedRealtime()).also { shownStopwatch = it }

    fun set(context: Context, next: Stopwatch) {
        shownStopwatch = next
        store(context).edit().putString("stopwatch", Json.encodeToString(next)).apply()
    }

    private fun save(context: Context, timers: List<Countdown>) {
        shownTimers = timers
        // The alarm may ring in a fresh process, so this has to be on disk before it is set.
        @SuppressLint("ApplySharedPref")
        store(context).edit().putString("timers", Json.encodeToString(timers)).remove("countdown").commit()
    }

    fun start(context: Context, length: Long, now: Long = System.currentTimeMillis()): Countdown {
        val next = Countdown(id = (list(context).maxOfOrNull { it.id } ?: 0) + 1).start(length, now)
        val lengths = (listOf(length) + lengths(context)).distinct().take(5)
        store(context).edit().putString("lengths", Json.encodeToString(lengths)).apply()
        put(context, next)
        return next
    }

    fun put(context: Context, next: Countdown) {
        val all = list(context)
        save(context, if (all.any { it.id == next.id }) all.map { if (it.id == next.id) next else it } else all + next)
        sync(context, next)
    }

    fun remove(context: Context, id: Int) {
        val gone = list(context).firstOrNull { it.id == id } ?: return
        save(context, list(context).filter { it.id != id })
        sync(context, gone.copy(end = null, ringing = false))
    }

    /** After a restart Android has forgotten the alarms; this sets them again. */
    fun refresh(context: Context, now: Long = System.currentTimeMillis()) {
        list(context).forEach { timer ->
            val end = timer.end ?: return@forEach
            if (end > now) sync(context, timer) else if (end < now - 60_000) remove(context, timer.id) else ring(context, timer.id)
        }
    }

    private fun sync(context: Context, countdown: Countdown) {
        val alarms = context.getSystemService(AlarmManager::class.java)
        val notices = context.getSystemService(NotificationManager::class.java)
        val ring = broadcast(context, TimerReceiver.RING, countdown.id)
        if (countdown.end == null) {
            alarms.cancel(ring)
            notices.cancel(COUNTING, countdown.id)
            if (!countdown.ringing) notices.cancel(RINGING, countdown.id)
            return
        }
        notices.cancel(RINGING, countdown.id)
        // Rings on time even when the phone is asleep. Android 12 lets people take that right away.
        runCatching { alarms.setAlarmClock(AlarmManager.AlarmClockInfo(countdown.end, open(context)), ring) }
            .onFailure { alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, countdown.end, ring) }
        notices.createNotificationChannel(
            NotificationChannel("timer", t("Running timer"), NotificationManager.IMPORTANCE_LOW),
        )
        notices.notify(
            COUNTING, countdown.id,
            Notification.Builder(context, "timer").setSmallIcon(R.drawable.ic_timer_status).setContentTitle(countdown.name.ifBlank { t("Timer") })
                .setWhen(countdown.end).setShowWhen(true).setUsesChronometer(true).setChronometerCountDown(true)
                .setOngoing(true).setCategory(Notification.CATEGORY_STOPWATCH).setContentIntent(open(context)).build(),
        )
    }

    internal fun ring(context: Context, id: Int) {
        val was = list(context).firstOrNull { it.id == id } ?: return
        if (!was.running) return
        put(context, was.copy(end = null, kept = 0, ringing = true))
        val notices = context.getSystemService(NotificationManager::class.java)
        notices.createNotificationChannel(
            NotificationChannel("timer_done", t("Timer finished"), NotificationManager.IMPORTANCE_HIGH).apply {
                setSound(
                    RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM),
                    AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).build(),
                )
                enableVibration(true)
            },
        )
        val notice = Notification.Builder(context, "timer_done").setSmallIcon(R.drawable.ic_timer_status)
            .setContentTitle(if (was.name.isBlank()) t("Time's up") else t("%s: time's up", was.name)).setCategory(Notification.CATEGORY_ALARM).setContentIntent(open(context))
            .setVisibility(Notification.VISIBILITY_PUBLIC)
            .addAction(Notification.Action.Builder(null, t("Stop"), broadcast(context, TimerReceiver.STOP, id)).build())
            .setDeleteIntent(broadcast(context, TimerReceiver.STOP, id))
            // Nobody is there: don't ring the battery flat.
            .setTimeoutAfter(5 * 60_000).build()
        notice.flags = notice.flags or Notification.FLAG_INSISTENT
        notices.notify(RINGING, id, notice)
    }

    private fun broadcast(context: Context, action: String, id: Int) = PendingIntent.getBroadcast(
        context, id, Intent(context, TimerReceiver::class.java).setAction(action).putExtra(TimerReceiver.ID, id), PendingIntent.FLAG_IMMUTABLE,
    )

    private fun open(context: Context) = openClock(context, "TIMER")

    private const val COUNTING = "counting"
    private const val RINGING = "ringing"
}

class TimerReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            RING -> Timers.ring(context, intent.getIntExtra(ID, 1))
            STOP -> Timers.remove(context, intent.getIntExtra(ID, 1))
        }
    }

    companion object {
        const val RING = "ring"
        const val STOP = "stop"
        const val ID = "id"
    }
}
