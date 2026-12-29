package dev.plainly.launcher.backup

import dev.plainly.launcher.habits.Habit
import dev.plainly.launcher.layout.isPerson
import dev.plainly.launcher.layout.HomeLook
import dev.plainly.launcher.clock.Alarm
import dev.plainly.launcher.clock.Bedtime
import dev.plainly.launcher.clock.City
import dev.plainly.launcher.layout.DOCK_SIZE
import dev.plainly.launcher.layout.HomeLayout
import dev.plainly.launcher.layout.WidgetKind
import dev.plainly.launcher.layout.isFolder
import dev.plainly.launcher.layout.isWidget
import dev.plainly.launcher.notes.Note
import kotlinx.serialization.EncodeDefault
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

private const val FORMAT = "plainly-backup"
private const val VERSION = 1
private val json = Json { ignoreUnknownKeys = true; prettyPrint = true }

/** Everything a person has set up, as one file. */
@OptIn(ExperimentalSerializationApi::class)
@Serializable
data class Backup(
    @EncodeDefault val format: String = FORMAT,
    @EncodeDefault val version: Int = VERSION,
    val layout: HomeLayout,
    val gestures: Map<String, String> = emptyMap(),
    val theme: String = "SYSTEM",
    val wallpaper: Boolean = true,
    val clock: Boolean = true,
    val accent: String = "EMBER",
    val iconShape: String = "LEAF",
    val home: HomeLook = HomeLook(),
    val builtIns: List<String> = emptyList(),
    val hidden: List<String> = emptyList(),
    val notes: List<Note> = emptyList(),
    val alarms: List<Alarm> = emptyList(),
    val bedtime: Bedtime? = null,
    val cities: List<City> = emptyList(),
    val habits: List<Habit> = emptyList(),
) {
    fun encode(): String = json.encodeToString(serializer(), this)

    /** The saved home screen with only apps that are here, and nothing that could break it. */
    fun layoutFor(installed: Set<String>): HomeLayout {
        // Every key once, wherever it appears first.
        val seen = mutableSetOf<String>()
        // Another app's widget is an id Android gave this installation; it means nothing later.
        val widgets = layout.widgets.filter { (key, widget) -> isWidget(key) && widget.kind != WidgetKind.APP }
        val folders = layout.folders.filterKeys(::isFolder)
            .mapValues { (_, folder) -> folder.copy(apps = folder.apps.filter { !isFolder(it) && !isPerson(it) && seen.add(it) }) }
        val dock = layout.dock.filter { seen.add(it) }.take(DOCK_SIZE)
        val pages = layout.pages.map { page -> page.filter { seen.add(it) } }
        return HomeLayout(pages = pages, dock = dock.filterNot(::isWidget), folders = folders, widgets = widgets, people = layout.people.filterKeys(::isPerson))
            .prune(installed)
    }

    sealed interface Read {
        data class Ok(val backup: Backup) : Read
        data object NotABackup : Read
        data object TooNew : Read
    }

    companion object {
        fun decode(text: String): Read = runCatching {
            // Look at the header first: a newer file may have a shape we can't decode.
            val header = json.parseToJsonElement(text).jsonObject
            when {
                header["format"]?.jsonPrimitive?.content != FORMAT -> Read.NotABackup
                header.getValue("version").jsonPrimitive.int > VERSION -> Read.TooNew
                else -> Read.Ok(json.decodeFromString(serializer(), text))
            }
        }.getOrDefault(Read.NotABackup)
    }
}
