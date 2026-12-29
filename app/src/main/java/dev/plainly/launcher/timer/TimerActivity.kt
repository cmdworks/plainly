package dev.plainly.launcher.timer

import android.content.Intent
import android.provider.AlarmClock
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.core.content.edit
import dev.plainly.launcher.clock.*
import dev.plainly.launcher.ui.*
import java.time.Instant
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.em
import android.os.Bundle
import android.os.SystemClock
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import dev.plainly.launcher.BuiltInActivity
import kotlinx.coroutines.delay
import java.util.Locale

enum class Tab(private val english: String) { ALARM("Alarm"), WORLD("World"), TIMER("Timer"), STOPWATCH("Stopwatch");

    val label get() = t(english)
}

/** The Clock. It keeps the Timer's name inside, so that its icon stays where people put it. */
class TimerActivity : BuiltInActivity() {
    private var tab by mutableStateOf(Tab.ALARM)
    /** An alarm another app asked for, filled in and waiting to be saved. */
    private var asked by mutableStateOf<Alarm?>(null)
    private var askedTimer by mutableStateOf("")

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val last = savedInstanceState?.getString(TAB) ?: getPreferences(MODE_PRIVATE).getString(TAB, null)
        tab = Tab.entries.firstOrNull { it.name == last } ?: Tab.ALARM
        if (savedInstanceState == null) open(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        open(intent)
    }

    private fun open(intent: Intent) {
        Tab.entries.firstOrNull { it.name == intent.getStringExtra(TAB) }?.let { tab = it }
        when (intent.action) {
            AlarmClock.ACTION_SHOW_ALARMS -> tab = Tab.ALARM
            AlarmClock.ACTION_SHOW_TIMERS -> tab = Tab.TIMER
            AlarmClock.ACTION_SET_ALARM -> { tab = Tab.ALARM; asked = askedAlarm(intent) }
            AlarmClock.ACTION_SET_TIMER -> {
                tab = Tab.TIMER
                askedTimer = digitsFor(intent.getIntExtra(AlarmClock.EXTRA_LENGTH, 0))
            }
        }
    }

    override fun onStart() {
        super.onStart()
        // Also after Android's settings were changed. Plans everything again if it was forgotten.
        Alarms.refresh(this)
        Nights.refresh(this)
        Timers.refresh(this)
        if (Ringer.now.isNotEmpty()) startActivity(Intent(this, RingActivity::class.java))
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString(TAB, tab.name)
    }

    @Composable
    override fun Content() {
        val tabs: @Composable () -> Unit = {
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(12.dp, 8.dp, 12.dp, 0.dp).selectableGroup()) {
                Tab.entries.forEach { Choice(it.label, it == tab) { tab = it; getPreferences(MODE_PRIVATE).edit { putString(TAB, it.name) } } }
            }
        }
        when (tab) {
            Tab.ALARM -> AlarmPage(tabs, asked) { asked = null }
            Tab.WORLD -> WorldPage(tabs)
            Tab.TIMER -> TimerPage(tabs, askedTimer) { askedTimer = "" }
            Tab.STOPWATCH -> StopwatchPage(tabs)
        }
    }

    companion object { const val TAB = "tab" }
}

/** Null when no time was given. */
internal fun askedAlarm(intent: Intent): Alarm? {
    val hour = intent.getIntExtra(AlarmClock.EXTRA_HOUR, -1)
    val minute = intent.getIntExtra(AlarmClock.EXTRA_MINUTES, 0)
    if (hour !in 0..23 || minute !in 0..59) return null
    // Calendar counts from Sunday, 1.
    val days = intent.getIntegerArrayListExtra(AlarmClock.EXTRA_DAYS).orEmpty().filter { it in 1..7 }.map { (it + 5) % 7 + 1 }.toSet()
    return Alarm(0, hour, minute, days, intent.getStringExtra(AlarmClock.EXTRA_MESSAGE).orEmpty().take(60))
}

/** What someone would type for this many seconds. */
internal fun digitsFor(seconds: Int): String =
    if (seconds !in 1..99 * 3600) "" else "%02d%02d%02d".format(Locale.ROOT, seconds / 3600, seconds / 60 % 60, seconds % 60).trimStart('0')

/** [clock] read again every [every] ms, only while [running] and on screen. */
@Composable
internal fun ticking(running: Boolean, every: Long, clock: () -> Long): Long {
    var now by remember { mutableLongStateOf(clock()) }
    val owner = LocalLifecycleOwner.current
    LaunchedEffect(running) {
        now = clock()
        if (running) owner.repeatOnLifecycle(Lifecycle.State.STARTED) { while (true) { now = clock(); delay(every) } }
    }
    // Between a tap and the first tick the last reading is too old.
    return if (running) maxOf(now, 0) else clock()
}

private val PRESETS = listOf(1, 3, 5, 10, 20).map { it * 60_000L }

private fun lengthLabel(length: Long) = if (length % 60_000 == 0L && length < 3_600_000) t("%s min", length / 60_000) else timeLabel(length)

@Composable
private fun TimerPage(tabs: @Composable () -> Unit, asked: String, onAsked: () -> Unit) {
    val context = LocalContext.current
    val timers = Timers.list(context)
    var adding by rememberSaveable { mutableStateOf(false) }
    var typed by rememberSaveable { mutableStateOf("") }
    LaunchedEffect(asked) { if (asked.isNotEmpty()) { typed = asked; adding = true; onAsked() } }
    var naming by rememberSaveable { mutableStateOf<Int?>(null) }
    val now = ticking(timers.any { it.running }, 200) { System.currentTimeMillis() }
    // On screen it rings at the second, even where Android would only let its alarm come late.
    timers.filter { it.end != null && it.end <= now }.forEach { LaunchedEffect(it.id, it.end) { Timers.ring(context, it.id) } }
    val rights = rememberRights(fullScreen = false)

    timers.firstOrNull { it.id == naming }?.let { timer ->
        return NamePage(t("Name"), timer.name, { naming = null }) { Timers.put(context, timer.copy(name = it)); naming = null }
    }
    if (timers.isEmpty() || adding) {
        if (timers.isNotEmpty()) BackHandler { adding = false; typed = "" }
        return NewTimer(tabs, typed, { typed = it }) {
            Timers.start(context, it)
            typed = ""
            adding = false
            rights.askFirst()
        }
    }

    val first = timers.filter { it.ringing }.ifEmpty { timers.filter { it.running }.ifEmpty { timers } }.minBy { it.left(now) }
    Skyline(
        if (first.ringing) 1f else 1 - first.left(now).toFloat() / first.total,
        {
            Bar {
                BackButton()
                BarButton(Glyph.PLUS, t("New timer")) { adding = true }
                TimerDot(first)
            }
        },
        sky = {
            tabs()
            Sky(first.name.ifBlank { if (first.running || first.ringing) t("Timer") else t("Paused") }) {
                Huge(leftLabel(first, now))
                Text(
                    if (first.ringing) t("Time's up") else first.end?.let { t("Rings at %s", clockTime(context, Instant.ofEpochMilli(it))) }.orEmpty(),
                    Modifier.padding(top = 6.dp),
                )
            }
        },
    ) {
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = BAR_ROOM)) {
            item(key = "rights") { RightsRow(rights, t("ring on time")) }
            if (timers.size == 1) item(key = "one") {
                Row(Modifier.padding(24.dp, 8.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    PlainButton(t("Cancel")) { Timers.remove(context, first.id) }
                    if (!first.ringing) PlainButton(t("+1 min")) { Timers.put(context, first.longer(60_000)) }
                    PlainButton(t("Name")) { naming = first.id }
                }
            } else items(timers, key = { it.id }) { timer -> TimerRow(timer, now) { naming = timer.id } }
        }
    }
}

// Rounded up, so it starts at the full time and ends at 0:00.
private fun leftLabel(timer: Countdown, now: Long) = if (timer.ringing) "0:00" else timeLabel(timer.left(now) + 999)

@Composable
private fun TimerDot(timer: Countdown) {
    val context = LocalContext.current
    when {
        timer.ringing -> MainDot(Glyph.STOP, t("Stop")) { Timers.remove(context, timer.id) }
        timer.running -> MainDot(Glyph.PAUSE, t("Pause")) { Timers.put(context, timer.pause(System.currentTimeMillis())) }
        else -> MainDot(Glyph.PLAY, t("Resume")) { Timers.put(context, timer.resume(System.currentTimeMillis())) }
    }
}

@Composable
private fun TimerRow(timer: Countdown, now: Long, onName: () -> Unit) {
    val context = LocalContext.current
    val name = timer.name.ifBlank { lengthLabel(timer.total) }
    var menu by remember { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth().padding(start = 24.dp, end = 12.dp, top = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(leftLabel(timer, now), style = NumberText.copy(fontSize = 32.sp, lineHeight = 36.sp, letterSpacing = (-0.03).em))
            Detail(if (timer.ringing) t("%s, time's up", name) else if (timer.running) name else t("%s, paused", name), maxLines = 1)
            LineProgress(if (timer.ringing) 1f else 1 - timer.left(now).toFloat() / timer.total, Modifier.padding(top = 6.dp, end = 8.dp), dot = 10.dp)
        }
        when {
            timer.ringing -> BarButton(Glyph.STOP, t("Stop %s", name)) { Timers.remove(context, timer.id) }
            timer.running -> BarButton(Glyph.PAUSE, t("Pause %s", name)) { Timers.put(context, timer.pause(System.currentTimeMillis())) }
            else -> BarButton(Glyph.PLAY, t("Resume %s", name)) { Timers.put(context, timer.resume(System.currentTimeMillis())) }
        }
        Box {
            BarButton(Glyph.MORE, t("More for %s", name)) { menu = true }
            AppMenu(
                menu,
                listOfNotNull(
                    MenuAction(t("Add 1 min"), glyph = Glyph.PLUS) { Timers.put(context, timer.longer(60_000)) }.takeIf { !timer.ringing },
                    MenuAction(t("Name"), glyph = Glyph.TYPE, run = onName),
                    MenuAction(t("Cancel"), danger = true, glyph = Glyph.TRASH) { Timers.remove(context, timer.id) },
                ),
            ) { menu = false }
        }
    }
}

@Composable
private fun NewTimer(tabs: @Composable () -> Unit, typed: String, onType: (String) -> Unit, onStart: (Long) -> Unit) {
    val context = LocalContext.current
    val lengths = remember { (Timers.lengths(context) + PRESETS).distinct().take(5).sorted() }
    Skyline(
        0f, { Bar { BackButton(); Text(typedTime(typed).takeIf { it > 0 }?.let { t("Start") }.orEmpty()); MainDot(Glyph.PLAY, t("Start"), enabled = typedTime(typed) > 0) { onStart(typedTime(typed)) } } },
        skyShare = 0.3f,
        sky = {
            tabs()
            Sky(t("New timer")) { TypedText(typedLabel(typed), typed.isEmpty()) }
        },
    ) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp)) {
            lengths.forEach { length -> Key(lengthLabel(length), 15.sp, Modifier.weight(1f).height(48.dp)) { onStart(length) } }
        }
        Keypad(listOf("00", "0", DELETE)) { key ->
            onType(if (key == DELETE) typed.dropLast(1) else (typed + key).trimStart('0').take(6))
        }
    }
}

internal const val DELETE = "⌫"

@Composable
internal fun TypedText(text: String, faint: Boolean) = Text(
    text, style = NumberText.copy(fontSize = 50.sp, lineHeight = 56.sp, letterSpacing = (-0.03).em), maxLines = 1, softWrap = false,
    color = if (faint) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
)

@Composable
internal fun ColumnScope.Keypad(last: List<String>, onKey: (String) -> Unit) {
    listOf(listOf("1", "2", "3"), listOf("4", "5", "6"), listOf("7", "8", "9"), last).forEach { row ->
        Row(Modifier.fillMaxWidth().weight(1f).padding(horizontal = 24.dp)) {
            row.forEach { key ->
                if (key.isEmpty()) Spacer(Modifier.weight(1f))
                else Key(key, 32.sp, Modifier.weight(1f).fillMaxHeight()) { onKey(key) }
            }
        }
    }
    Spacer(Modifier.height(BAR_ROOM - 16.dp))
}

@Composable
internal fun NamePage(title: String, was: String, onBack: () -> Unit, onSave: (String) -> Unit) {
    var name by rememberSaveable { mutableStateOf(was) }
    BackHandler(onBack = onBack)
    Page(title) {
        LineField(name, t("Name"), ready = true) { name = it.take(40) }
        MainButton(t("Save"), Modifier.padding(24.dp, 20.dp)) { onSave(name.trim()) }
    }
}

/** Bare figures on the ground. */
@Composable
internal fun Key(key: String, size: TextUnit, modifier: Modifier, onClick: () -> Unit) = Box(
    modifier.clip(CircleShape).clickable(role = Role.Button, onClick = onClick).semantics { if (key == DELETE) contentDescription = t("Delete") },
    contentAlignment = Alignment.Center,
) {
    if (key == DELETE) LineIcon(Glyph.DELETE, 28.dp)
    else Text(key, fontSize = size, fontFamily = if (size > 20.sp) Heading else null, maxLines = 1)
}

/** A small name over what the sky shows. */
@Composable
internal fun ColumnScope.Sky(name: String, content: @Composable ColumnScope.() -> Unit) = Column(
    Modifier.weight(1f).fillMaxWidth().padding(28.dp, 4.dp, 28.dp, 20.dp), verticalArrangement = Arrangement.Bottom,
) {
    Detail(name)
    content()
}

@Composable
private fun StopwatchPage(tabs: @Composable () -> Unit) {
    val context = LocalContext.current
    val watch = Timers.stopwatch(context)
    val running = watch.since != null
    val now = ticking(running, 50) { SystemClock.elapsedRealtime() }
    val clock = SystemClock::elapsedRealtime
    fun label(millis: Long) = timeLabel(millis) + String.format(Locale.ROOT, ".%02d", millis / 10 % 100)
    val passed = watch.passed(now).coerceAtLeast(0)

    Skyline(
        passed % 60_000 / 60_000f,
        {
            Bar {
                BackButton()
                if (watch.laps.isNotEmpty()) BarButton(Glyph.SHARE, t("Share laps")) {
                    val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, lapsText(watch.laps, ::label))
                    context.startActivity(Intent.createChooser(send, null))
                }
                if (running) MainDot(Glyph.STOP, t("Stop")) { Timers.set(context, watch.stop(clock())) }
                else MainDot(Glyph.PLAY, if (watch.before > 0) t("Resume") else t("Start")) { Timers.set(context, watch.start(clock())) }
            }
        },
        sky = { tabs(); Sky(t("Stopwatch")) { Huge(label(passed)) } },
    ) {
        if (running) PlainButton(t("Lap"), Modifier.padding(24.dp, 8.dp)) { Timers.set(context, watch.lap(clock())) }
        else if (watch.before > 0) PlainButton(t("Reset"), Modifier.padding(24.dp, 8.dp)) { Timers.set(context, Stopwatch()) }
        val each = lapLengths(watch.laps)
        val fastest = each.minOrNull()
        val slowest = each.maxOrNull()
        LazyColumn(Modifier.weight(1f).fillMaxWidth(), contentPadding = PaddingValues(bottom = BAR_ROOM)) {
            itemsIndexed(watch.laps.reversed()) { i, total ->
                val number = watch.laps.size - i
                val length = each[number - 1]
                val mark = if (each.size < 3 || fastest == slowest) "" else if (length == fastest) t(", fastest") else if (length == slowest) t(", slowest") else ""
                Row(Modifier.fillMaxWidth().padding(24.dp, 10.dp)) {
                    Text(t("Lap %s%s", number, mark), Modifier.weight(1f), color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(label(length), Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge.copy(fontFeatureSettings = "tnum"))
                    Text(label(total), color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

/** Each lap's own length, from the total at each. */
internal fun lapLengths(laps: List<Long>) = laps.mapIndexed { i, total -> total - (laps.getOrNull(i - 1) ?: 0) }

internal fun lapsText(laps: List<Long>, label: (Long) -> String) =
    lapLengths(laps).mapIndexed { i, length -> t("Lap %s\t%s\t%s", i + 1, label(length), label(laps[i])) }.joinToString("\n")
