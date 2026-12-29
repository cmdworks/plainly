package dev.plainly.launcher

import kotlinx.serialization.json.Json
import dev.plainly.launcher.layout.homeLook
import dev.plainly.launcher.layout.HomeLook
import dev.plainly.launcher.notes.Reminders
import android.app.Application
import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.edit
import dev.plainly.launcher.backup.Backup
import dev.plainly.launcher.gesture.Gesture
import dev.plainly.launcher.gesture.GestureAction
import dev.plainly.launcher.layout.HomeLayout
import dev.plainly.launcher.layout.LayoutStore
import dev.plainly.launcher.notes.Note
import dev.plainly.launcher.notes.NoteStore
import dev.plainly.launcher.notes.mergeNotes
import dev.plainly.launcher.notes.withoutExpired
import dev.plainly.launcher.ui.Accent
import dev.plainly.launcher.ui.IconShape
import dev.plainly.launcher.ui.ThemeMode
import dev.plainly.launcher.ui.accent
import dev.plainly.launcher.ui.iconShape
import java.io.File
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Layout and theme, held once per process. Android keeps separate activities for "opened as an app"
 * and "used as home"; with their own copies, the older one would save over the newer one.
 */
class LauncherState(private val context: Context) {
    private val prefs = context.getSharedPreferences("settings", Context.MODE_PRIVATE)
    private val file = File(context.filesDir, "layout.json")
    private val store = LayoutStore(file)
    private val disk = Executors.newSingleThreadScheduledExecutor()

    /** True until the dock has been filled on a fresh install. */
    var needsDefaultDock = !file.exists()

    var layout by mutableStateOf(store.load())
        private set

    var theme by mutableStateOf(
        runCatching { ThemeMode.valueOf(prefs.getString("theme", null)!!) }.getOrDefault(ThemeMode.SYSTEM),
    )
        private set

    private val actions = mutableStateMapOf<Gesture, GestureAction>().apply {
        Gesture.entries.forEach { put(it, GestureAction.decode(prefs.getString(it.prefKey, null), it.default)) }
    }

    fun action(gesture: Gesture): GestureAction = actions[gesture] ?: gesture.default

    fun choose(gesture: Gesture, action: GestureAction) {
        actions[gesture] = action
        prefs.edit { putString(gesture.prefKey, action.encode()) }
    }

    private val Gesture.prefKey get() = "gesture_$name"

    /** Show the phone's wallpaper behind home, in place of the plain sky and ground. */
    var wallpaper by mutableStateOf(prefs.getBoolean("wallpaper", false))
        private set

    /** The large date and time at the top of home. */
    var clock by mutableStateOf(prefs.getBoolean("clock", true))
        private set

    fun showClock(on: Boolean) {
        clock = on
        prefs.edit { putBoolean("clock", on) }
    }

    fun showWallpaper(on: Boolean) {
        wallpaper = on
        prefs.edit { putBoolean("wallpaper", on) }
    }

    init {
        accent = Accent.entries.firstOrNull { it.name == prefs.getString("accent", null) } ?: Accent.EMBER
        iconShape = IconShape.entries.firstOrNull { it.name == prefs.getString("iconShape", null) } ?: IconShape.LEAF
        homeLook = prefs.getString("home", null)?.let { runCatching { Json.decodeFromString<HomeLook>(it) }.getOrNull() } ?: HomeLook()
    }

    fun chooseHome(next: HomeLook) {
        homeLook = next.copy(columns = next.columns.coerceIn(4, 5))
        prefs.edit { putString("home", Json.encodeToString(homeLook)) }
    }

    fun chooseAccent(next: Accent) {
        accent = next
        prefs.edit { putString("accent", next.name) }
    }

    fun chooseIconShape(next: IconShape) {
        iconShape = next
        prefs.edit { putString("iconShape", next.name) }
    }

    /** Apps left out of the drawer and search. */
    var hidden by mutableStateOf(prefs.getStringSet("hidden", null).orEmpty().toSet())
        private set

    fun hide(key: String, hide: Boolean) = hideOnly(if (hide) hidden + key else hidden - key)

    private fun hideOnly(keys: Set<String>) {
        hidden = keys
        prefs.edit { putStringSet("hidden", keys) }
    }

    /** Deleted notes stay behind; locked ones too unless asked for, as the file is not encrypted. */
    fun snapshot(builtIns: Collection<BuiltIn>, withLocked: Boolean) = Backup(
        layout = layout,
        gestures = Gesture.entries.associate { it.name to action(it).encode() },
        theme = theme.name,
        wallpaper = wallpaper,
        clock = clock,
        accent = accent.name,
        iconShape = iconShape.name,
        home = homeLook,
        builtIns = builtIns.map { it.name },
        hidden = hidden.sorted(),
        notes = notes.filter { it.deleted == null && (withLocked || !it.locked) },
    )

    /** Replaces the setup. [installed] are the app keys that exist once built-ins are switched. */
    fun restore(backup: Backup, installed: Set<String>, photos: File? = null) {
        chooseHome(backup.home)
        update(backup.layoutFor(installed))
        Gesture.entries.forEach { choose(it, GestureAction.decode(backup.gestures[it.name], it.default)) }
        chooseTheme(ThemeMode.entries.firstOrNull { it.name == backup.theme } ?: ThemeMode.SYSTEM)
        showWallpaper(backup.wallpaper)
        showClock(backup.clock)
        chooseAccent(Accent.entries.firstOrNull { it.name == backup.accent } ?: Accent.EMBER)
        chooseIconShape(IconShape.entries.firstOrNull { it.name == backup.iconShape } ?: IconShape.LEAF)
        hideOnly(backup.hidden.toSet())
        backup.notes.flatMap { it.photos }.forEach { name ->
            val from = File(photos ?: return@forEach, name)
            val to = File(notePhotos.apply { mkdirs() }, name)
            if (from.exists() && !to.exists()) from.renameTo(to)
        }
        // What an old backup was to remind of is long past.
        val now = System.currentTimeMillis()
        changeNotes(mergeNotes(notes, backup.notes.map { if (it.remind != null && it.remind <= now) it.copy(remind = null) else it }))
        needsDefaultDock = false
    }

    private val noteFile = File(context.filesDir, "notes.json")
    private val noteStore = NoteStore(noteFile)
    private val notesWaiting = AtomicBoolean(false)
    val notePhotos = File(context.filesDir, "note-photos")

    var notes by mutableStateOf(noteStore.load())
        private set

    fun changeNotes(next: List<Note>) {
        val times = notes.mapNotNull { note -> note.remind.takeIf { note.deleted == null } }
        notes = next
        if (next.mapNotNull { note -> note.remind.takeIf { note.deleted == null } } != times) Reminders.plan(context, next)
        // Typing makes a change per letter; the disk gets one write for all of them.
        if (notesWaiting.compareAndSet(false, true)) disk.schedule(::writeNotes, 400, TimeUnit.MILLISECONDS)
    }

    private fun writeNotes() {
        if (notesWaiting.getAndSet(false)) runCatching { noteStore.save(notes) }
    }

    fun flushNotes() = disk.execute(::writeNotes)

    /** Drops notes deleted long ago, and photos no note uses. */
    fun tidyNotes() {
        val kept = withoutExpired(notes, System.currentTimeMillis())
        if (kept != notes) changeNotes(kept)
        // With an unreadable notes file set aside, its photos may still be wanted.
        if (File(noteFile.path + ".bad").exists()) return
        val used = kept.flatMap { it.photos }.toSet()
        disk.execute { notePhotos.listFiles().orEmpty().filter { it.name !in used }.forEach(File::delete) }
    }

    var welcomed: Boolean
        get() = prefs.getBoolean("welcomed", false)
        set(value) = prefs.edit { putBoolean("welcomed", value) }

    fun update(next: HomeLayout) {
        if (next == layout) return
        layout = next
        disk.execute { runCatching { store.save(next) } }
    }

    fun chooseTheme(mode: ThemeMode) {
        theme = mode
        prefs.edit { putString("theme", mode.name) }
    }
}

class PlainlyApp : Application() {
    val state by lazy { LauncherState(this) }
}
