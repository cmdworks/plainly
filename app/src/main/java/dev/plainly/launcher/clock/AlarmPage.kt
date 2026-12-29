package dev.plainly.launcher.clock

import android.content.Intent
import android.media.AudioManager
import android.media.RingtoneManager
import android.net.Uri
import android.provider.Settings
import android.text.format.DateFormat
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.core.content.IntentCompat
import androidx.core.net.toUri
import dev.plainly.launcher.timer.*
import dev.plainly.launcher.ui.*
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.TextStyle

private fun Alarm.clock(context: android.content.Context) = clockTime(context, LocalDate.now().atTime(time).atZone(ZoneId.systemDefault()).toInstant())

private const val NEW = 0
private const val NONE = -1

/** [asked] is an alarm another app wants; it is only filled in. */
@Composable
fun AlarmPage(tabs: @Composable () -> Unit, asked: Alarm?, onAsked: () -> Unit) {
    val context = LocalContext.current
    val alarms = Alarms.list(context)
    val zone = ZoneId.systemDefault()
    var open by rememberSaveable { mutableIntStateOf(NONE) }
    var typing by rememberSaveable { mutableStateOf(false) }
    var bedtime by rememberSaveable { mutableStateOf(false) }
    val rights = rememberRights(fullScreen = true)
    val now = Instant.ofEpochMilli(ticking(true, 1000) { System.currentTimeMillis() })

    if (asked != null) return TimeEntry(t("New alarm"), asked.time, asked.days, onAsked) { time, days ->
        Alarms.put(context, asked.copy(id = Alarms.newId(context), hour = time.hour, minute = time.minute, days = days.orEmpty()))
        rights.askFirst()
        onAsked()
    }
    val chosen = alarms.firstOrNull { it.id == open }
    if (typing) return TimeEntry(
        if (chosen == null) t("New alarm") else t("Change time"), chosen?.time, chosen?.days ?: emptySet(), { typing = false },
    ) { time, days ->
        val from = chosen ?: Alarm(Alarms.newId(context), 0, 0)
        Alarms.put(context, from.copy(hour = time.hour, minute = time.minute, days = days.orEmpty(), on = true, snoozed = null, skipped = null))
        rights.askFirst()
        typing = false
    }
    if (chosen != null) return AlarmDetails(chosen, now, onTime = { typing = true }) { open = NONE }
    if (bedtime) return BedtimePage { bedtime = false }

    val next = Alarms.next(context, now)
    Skyline(
        next?.let { 1 - (Duration.between(now, it).toMinutes() / 1440f).coerceIn(0f, 1f) },
        { Bar { BackButton(); MainDot(Glyph.PLUS, t("New alarm")) { open = NEW; typing = true } } },
        sky = {
            tabs()
            Sky(if (next == null) t("Alarm") else t("Next alarm")) {
                Huge(next?.let { clockTime(context, it) } ?: t("None"))
                Text(next?.let { untilLabel(Duration.between(now, it)) } ?: t("No alarm is on"), Modifier.padding(top = 6.dp))
            }
        },
    ) {
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = BAR_ROOM)) {
            if (alarms.isNotEmpty()) item(key = "rights") {
                RightsRow(rights, t("ring"))
                if (context.getSystemService(AudioManager::class.java).getStreamVolume(AudioManager.STREAM_ALARM) == 0) {
                    Text(t("The phone's alarm volume is at zero."), Modifier.padding(24.dp, 4.dp, 24.dp, 16.dp), color = MaterialTheme.colorScheme.error)
                }
            }
            items(alarms.sortedBy { it.time }, key = { it.id }) { alarm ->
                AlarmRow(alarm, now, zone, onOpen = { open = alarm.id }) { Alarms.switch(context, alarm, it) }
            }
            item(key = "more") {
                val bed = Nights.bedtime(context)
                if (alarms.isNotEmpty()) Hairline()
                TextRow(t("Bedtime"), if (bed.on) clockTime(context, bed.start(now)) else t("Off")) { bedtime = true }
                TextRow(t("Night clock"), t("While charging")) {
                    runCatching { context.startActivity(Intent(Settings.ACTION_DREAM_SETTINGS)) }
                }
            }
        }
    }
}

private fun Bedtime.start(now: Instant) = now.atZone(ZoneId.systemDefault()).toLocalDate().atTime(hour, minute).atZone(ZoneId.systemDefault()).toInstant()

private fun about(alarm: Alarm, now: Instant, zone: ZoneId, context: android.content.Context): String {
    val state = when {
        alarm.snoozed != null && alarm.snoozed > now.toEpochMilli() -> t("Again at %s", clockTime(context, Instant.ofEpochMilli(alarm.snoozed)))
        alarm.days.isNotEmpty() || !alarm.on -> daysLabel(alarm.days)
        alarm.next(now, zone)?.atZone(zone)?.toLocalDate() == now.atZone(zone).toLocalDate() -> t("Today")
        else -> t("Tomorrow")
    }
    val skipped = alarm.skipped?.takeIf { it >= now.atZone(zone).toLocalDate().toEpochDay() && alarm.on }
    return listOfNotNull(alarm.label.ifBlank { null }, state, skipped?.let { t("skips %s", dayName(LocalDate.ofEpochDay(it).dayOfWeek.value)) }).joinToString(", ")
}

@Composable
private fun AlarmRow(alarm: Alarm, now: Instant, zone: ZoneId, onOpen: () -> Unit, onSwitch: (Boolean) -> Unit) {
    val context = LocalContext.current
    val live = alarm.on || alarm.snoozed != null
    val time = alarm.clock(context)
    Row(
        Modifier.fillMaxWidth().clickable(onClickLabel = t("Change"), onClick = onOpen).padding(start = 24.dp, end = 12.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                time, style = NumberText.copy(fontSize = 36.sp, lineHeight = 40.sp, letterSpacing = (-0.03).em), maxLines = 1,
                color = if (live) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Detail(about(alarm, now, zone, context), maxLines = 1)
        }
        Box(
            Modifier.size(76.dp, 56.dp).clip(CircleShape).toggleable(live, role = Role.Switch, onValueChange = onSwitch).semantics { contentDescription = t("Alarm %s", time) },
            contentAlignment = Alignment.Center,
        ) { LineSwitch(live) }
    }
}

/** Typed, as a number is quicker than a wheel. [days] is null where days have no meaning. */
@Composable
internal fun TimeEntry(title: String, was: LocalTime?, days: Set<Int>?, onBack: () -> Unit, onDone: (LocalTime, Set<Int>?) -> Unit) {
    val context = LocalContext.current
    val half = !DateFormat.is24HourFormat(context)
    var digits by rememberSaveable { mutableStateOf("") }
    var pm by rememberSaveable { mutableStateOf(was != null && was.hour >= 12) }
    var chosen by rememberSaveable { mutableStateOf(days?.toList()) }
    val time = if (digits.isEmpty()) was?.let { if (half) it.withHour(it.hour % 12 + if (pm) 12 else 0) else it } else typedAlarm(digits, pm.takeIf { half })
    BackHandler(onBack = onBack)
    Skyline(
        time?.let(::dayPassed),
        {
            Bar {
                BarButton(Glyph.BACK, t("Back"), onClick = onBack)
                if (half) Row {
                    Choice("AM", !pm) { pm = false }
                    Choice("PM", pm) { pm = true }
                }
                MainDot(Glyph.CHECK, t("Save"), enabled = time != null) { time?.let { onDone(it, chosen?.toSet()) } }
            }
        },
        skyShare = 0.26f,
        sky = {
            Sky(title) {
                val shown = when {
                    digits.isEmpty() -> was?.let { "%d:%02d".format(if (half) (it.hour + 11) % 12 + 1 else it.hour, it.minute) } ?: "0:00"
                    digits.length <= 2 -> "$digits:00"
                    else -> digits.dropLast(2) + ":" + digits.takeLast(2)
                }
                TypedText(shown, faint = digits.isEmpty())
            }
        },
    ) {
        chosen?.let { on ->
            Days(on.toSet()) { chosen = it.toList() }
            Detail(daysLabel(on.toSet()), Modifier.padding(24.dp, 4.dp))
        }
        Keypad(listOf("", "0", DELETE)) { key ->
            digits = if (key == DELETE) digits.dropLast(1) else (digits + key).take(4)
        }
    }
}

/** A circle for each day, the week starting where the person's calendar does. */
@Composable
private fun Days(on: Set<Int>, onChange: (Set<Int>) -> Unit) = Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
    val first = remember { java.time.temporal.WeekFields.of(java.util.Locale.getDefault()).firstDayOfWeek.value }
    (0..6).map { (first - 1 + it) % 7 + 1 }.forEach { day ->
        val chosen = day in on
        Box(
            Modifier.weight(1f).height(48.dp).clip(CircleShape)
                .toggleable(chosen, role = Role.Checkbox) { onChange(if (it) on + day else on - day) }
                .semantics { contentDescription = dayName(day, TextStyle.FULL) },
            contentAlignment = Alignment.Center,
        ) {
            if (chosen) Box(Modifier.size(38.dp).background(Ember, CircleShape))
            Text(
                dayName(day, TextStyle.NARROW), fontWeight = if (chosen) FontWeight.SemiBold else FontWeight.Normal,
                color = if (chosen) OnEmber else MaterialTheme.colorScheme.onSurface,
            )
        }
    }
}

@Composable
private fun AlarmDetails(alarm: Alarm, now: Instant, onTime: () -> Unit, onClose: () -> Unit) {
    val context = LocalContext.current
    val zone = ZoneId.systemDefault()
    var naming by rememberSaveable { mutableStateOf(false) }
    fun change(next: Alarm) = Alarms.put(context, next)
    val sounds = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val data = result.data ?: return@rememberLauncherForActivityResult
        if (result.resultCode != android.app.Activity.RESULT_OK) return@rememberLauncherForActivityResult
        val uri = IntentCompat.getParcelableExtra(data, RingtoneManager.EXTRA_RINGTONE_PICKED_URI, Uri::class.java)
            ?.takeIf { it != RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM) }
        change(alarm.copy(sound = uri?.toString(), soundName = uri?.let { runCatching { RingtoneManager.getRingtone(context, it).getTitle(context) }.getOrNull() }))
    }
    if (naming) return NamePage(t("Label"), alarm.label, { naming = false }) { change(alarm.copy(label = it)); naming = false }
    BackHandler(onBack = onClose)
    Page(
        alarm.clock(context), alarm.next(now, zone)?.let { untilLabel(Duration.between(now, it)) } ?: t("Off"),
        bar = {
            Bar {
                BackButton()
                BarButton(Glyph.TRASH, t("Delete alarm")) { Alarms.remove(context, alarm.id); onClose() }
                BarText(t("Change time"), onClick = onTime)
            }
        },
    ) {
        SwitchRow(t("On"), alarm.on || alarm.snoozed != null) { Alarms.switch(context, alarm, it) }
        GroupName(daysLabel(alarm.days))
        Days(alarm.days) { change(alarm.copy(days = it, skipped = null)) }
        Spacer(Modifier.height(8.dp))
        if (alarm.on && alarm.days.isNotEmpty()) {
            val skips = alarm.skipped != null
            val day = alarm.copy(skipped = null, snoozed = null).next(now, zone)?.atZone(zone)?.dayOfWeek?.value
            SwitchRow(t("Skip the next one"), skips, day?.let { dayName(it, TextStyle.FULL) }) { change(if (it) alarm.skipNext(now, zone) else alarm.copy(skipped = null)) }
        }
        Hairline()
        TextRow(t("Label"), alarm.label.ifBlank { t("None") }) { naming = true }
        TextRow(t("Sound"), alarm.soundName ?: if (alarm.sound == null) t("Phone's own") else t("Chosen")) {
            val pick = Intent(RingtoneManager.ACTION_RINGTONE_PICKER)
                .putExtra(RingtoneManager.EXTRA_RINGTONE_TYPE, RingtoneManager.TYPE_ALARM)
                .putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_SILENT, false)
                .putExtra(RingtoneManager.EXTRA_RINGTONE_DEFAULT_URI, RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM))
                .putExtra(RingtoneManager.EXTRA_RINGTONE_EXISTING_URI, alarm.sound?.toUri() ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM))
            runCatching { sounds.launch(pick) }
        }
        SwitchRow(t("Start quietly"), alarm.rising, t("Grows louder over 40 seconds")) { change(alarm.copy(rising = it)) }
        SwitchRow(t("Vibrate"), alarm.vibrate) { change(alarm.copy(vibrate = it)) }
        Hairline()
        GroupName(t("Snooze"))
        Row(Modifier.padding(horizontal = 12.dp)) {
            listOf(5, 10, 15, 20).forEach { Choice(t("%s min", it), alarm.snooze == it) { change(alarm.copy(snooze = it)) } }
        }
    }
}

@Composable
private fun BedtimePage(onClose: () -> Unit) {
    val context = LocalContext.current
    val bed = Nights.bedtime(context)
    var typing by rememberSaveable { mutableStateOf<String?>(null) }
    when (typing) {
        "bed" -> return TimeEntry(t("Go to bed"), LocalTime.of(bed.hour, bed.minute), null, { typing = null }) { time, _ ->
            Nights.set(context, bed.copy(hour = time.hour, minute = time.minute)); typing = null
        }
        "wake" -> return TimeEntry(t("Wake up"), LocalTime.of(bed.wakeHour, bed.wakeMinute), null, { typing = null }) { time, _ ->
            Nights.set(context, bed.copy(wakeHour = time.hour, wakeMinute = time.minute)); typing = null
        }
    }
    BackHandler(onBack = onClose)
    fun label(hour: Int, minute: Int) = Alarm(0, hour, minute).clock(context)
    Page(t("Bedtime"), t("A reminder when it's time for bed, and a calmer phone until morning.")) {
        SwitchRow(t("Bedtime"), bed.on) { Nights.set(context, bed.copy(on = it)) }
        TextRow(t("Go to bed"), label(bed.hour, bed.minute)) { typing = "bed" }
        TextRow(t("Wake up"), label(bed.wakeHour, bed.wakeMinute)) { typing = "wake" }
        Hairline()
        SwitchRow(t("Dark at night"), bed.dark, t("Plainly only")) { Nights.set(context, bed.copy(dark = it)) }
        SwitchRow(t("Do Not Disturb"), bed.quiet, t("Alarms still ring")) {
            Nights.set(context, bed.copy(quiet = it))
            if (it && !Nights.mayQuiet(context)) runCatching { context.startActivity(Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS)) }
        }
        Detail(t("\"Wake up\" ends the night. It doesn't ring: set an alarm for that."), Modifier.padding(24.dp, 12.dp))
    }
}
