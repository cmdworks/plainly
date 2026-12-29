package dev.plainly.launcher.habits

import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.edit
import dev.plainly.launcher.BuiltIn
import dev.plainly.launcher.R
import dev.plainly.launcher.clock.ClockReceiver
import dev.plainly.launcher.clock.canRingOnTime
import dev.plainly.launcher.ui.t
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId

@Serializable
data class Habit(
    val id: Int, val name: String,
    /** The days it was done, as days since 1970. */
    val done: Set<Long> = emptySet(),
    /** When to be reminded, in minutes after midnight. */
    val remind: Int? = null,
) {
    fun ticked(day: LocalDate) = day.toEpochDay().let { copy(done = if (it in done) done - it else done + it) }

    /** Days in a row up to today; today itself may still be to come. */
    fun streak(today: LocalDate): Int {
        val from = today.toEpochDay().let { if (it in done) it else it - 1 }
        return generateSequence(from) { it - 1 }.takeWhile { it in done }.count()
    }

    /** The next time to be reminded: not on a day it is already done. */
    fun next(after: LocalDateTime): LocalDateTime? {
        val time = LocalTime.ofSecondOfDay((remind ?: return null) * 60L)
        val today = after.toLocalDate()
        return (0L..366L).asSequence().map(today::plusDays).filter { it.toEpochDay() !in done }.map { it.atTime(time) }.firstOrNull { it.isAfter(after) }
    }
}

/** Adds [theirs] to [mine]; the same name is the same habit, and no done day is lost. */
fun mergeHabits(mine: List<Habit>, theirs: List<Habit>): List<Habit> {
    var id = mine.maxOfOrNull { it.id } ?: 0
    return mine.map { one -> one.copy(done = one.done + theirs.filter { it.name == one.name }.flatMap { it.done }) } +
        theirs.filter { new -> mine.none { it.name == new.name } }.distinctBy { it.name }
            .map { it.copy(id = ++id, remind = it.remind?.takeIf { minute -> minute in 0 until 24 * 60 }) }
}

/** The habits. Android holds the next reminder; nothing runs while it waits. */
object Habits {
    private val json = Json { ignoreUnknownKeys = true }
    private var shown by mutableStateOf<List<Habit>?>(null)

    private fun store(context: Context) = context.getSharedPreferences("habits", Context.MODE_PRIVATE)

    fun list(context: Context): List<Habit> = shown ?: store(context).getString("habits", null)
        ?.let { runCatching { json.decodeFromString<List<Habit>>(it) }.getOrNull() }.orEmpty().also { shown = it }

    fun set(context: Context, habits: List<Habit>, now: LocalDateTime = LocalDateTime.now()) {
        shown = habits
        store(context).edit { putString("habits", json.encodeToString(habits)) }
        plan(context, now)
    }

    fun plan(context: Context, now: LocalDateTime = LocalDateTime.now()) {
        val alarms = context.getSystemService(AlarmManager::class.java)
        val wake = PendingIntent.getBroadcast(
            context, 0, Intent(context, ClockReceiver::class.java).setAction(ClockReceiver.HABIT), PendingIntent.FLAG_IMMUTABLE,
        )
        val next = if (BuiltIn.HABITS.isOn(context)) list(context).mapNotNull { it.next(now) }.minOrNull() else null
        store(context).edit { putString("planned", next?.toString()) }
        val at = next?.atZone(ZoneId.systemDefault())?.toInstant()?.toEpochMilli() ?: return alarms.cancel(wake)
        runCatching { check(canRingOnTime(context)); alarms.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, wake) }
            .onFailure { alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, wake) }
    }

    /** Reminds of what was due and is not done, if it is still that day, and plans the next. Only after the first unlock. */
    fun refresh(context: Context, now: LocalDateTime = LocalDateTime.now()) {
        val planned = store(context).getString("planned", null)?.let { runCatching { LocalDateTime.parse(it) }.getOrNull() }
        if (planned != null && !planned.isAfter(now) && planned.toLocalDate() == now.toLocalDate() && BuiltIn.HABITS.isOn(context)) {
            val due = list(context).filter { habit -> habit.next(planned.minusSeconds(1))?.let { !it.isAfter(now) } == true }
            if (due.isNotEmpty()) show(context, due)
        }
        plan(context, now)
    }

    private fun show(context: Context, due: List<Habit>) {
        val notices = context.getSystemService(NotificationManager::class.java)
        notices.createNotificationChannel(NotificationChannel("habits", t("Habit reminders"), NotificationManager.IMPORTANCE_DEFAULT))
        val open = PendingIntent.getActivity(context, 0, Intent(context, HabitsActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        notices.notify(
            "habits", 1,
            Notification.Builder(context, "habits").setSmallIcon(R.drawable.ic_timer_status).setCategory(Notification.CATEGORY_REMINDER)
                .setContentTitle(due.joinToString(", ") { it.name }).setContentText(t("Not ticked yet today"))
                .setAutoCancel(true).setContentIntent(open).build(),
        )
    }
}
