package dev.plainly.launcher.notes

import dev.plainly.launcher.ui.t
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import dev.plainly.launcher.layout.writeSynced
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption

@Serializable
data class Note(
    val id: Long,
    val text: String,
    val edited: Long,
    val bold: List<Span> = emptyList(),
    val headings: List<Int> = emptyList(),
    /** File names in the note photo folder. */
    val photos: List<String> = emptyList(),
    val pinned: Boolean = false,
    val folder: String? = null,
    /** Hidden behind the phone's own lock. Not encrypted. */
    val locked: Boolean = false,
    /** When it was moved to "Recently deleted". */
    val deleted: Long? = null,
    /** When to be reminded of it. */
    val remind: Long? = null,
) {
    private val lines get() = text.lineSequence().map { it.removePrefix(markerOf(it).orEmpty()).trim() }.filter { it.isNotEmpty() }
    val title get() = lines.firstOrNull() ?: if (photos.isEmpty()) "" else t("Photo")
    val preview get() = lines.drop(1).firstOrNull().orEmpty()
    val doc get() = Doc(text, bold, headings).repaired()
}

/** A note out of what another app shared, or null if there is nothing in it. */
fun sharedNote(subject: String?, text: String?, now: Long): Note? {
    val whole = listOfNotNull(subject?.trim(), text?.trim()).filter { it.isNotEmpty() }.distinct().joinToString("\n")
        .replace("\r\n", "\n").replace('\r', '\n')
    return if (whole.isEmpty()) null else Note(now, whole.take(MAX_SHARED), now)
}

/** Longer texts would make typing slow. */
const val MAX_SHARED = 100_000

const val KEEP_DELETED_DAYS = 30

fun withoutExpired(notes: List<Note>, now: Long) =
    notes.filterNot { it.deleted != null && now - it.deleted > KEEP_DELETED_DAYS * 24 * 60 * 60 * 1000L }

sealed interface NoteFilter {
    data object All : NoteFilter
    data object Deleted : NoteFilter
    data class Folder(val name: String) : NoteFilter
}

fun folderNames(notes: List<Note>) = notes.filter { it.deleted == null }.mapNotNull { it.folder }.distinct().sortedBy { it.lowercase() }

fun notesIn(notes: List<Note>, filter: NoteFilter) = notes.filter {
    when (filter) {
        NoteFilter.All -> it.deleted == null
        NoteFilter.Deleted -> it.deleted != null
        is NoteFilter.Folder -> it.deleted == null && it.folder == filter.name
    }
}.sortedWith(compareByDescending<Note> { it.pinned }.thenByDescending { it.edited })

class NoteStore(private val file: File) {
    private val json = Json { ignoreUnknownKeys = true }
    private val list = ListSerializer(Note.serializer())

    fun load(): List<Note> {
        if (!file.exists()) return emptyList()
        return runCatching { json.decodeFromString(list, file.readText()) }.getOrElse {
            // Keep what we cannot read rather than overwrite it on the next save.
            file.renameTo(File(file.path + ".bad"))
            emptyList()
        }
    }

    fun save(notes: List<Note>) {
        val temp = File(file.path + ".tmp")
        writeSynced(temp, json.encodeToString(list, notes))
        Files.move(temp.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE)
    }
}

/** Newest first. The same note in both keeps whichever was edited last; nothing is dropped. */
fun mergeNotes(mine: List<Note>, theirs: List<Note>) =
    (mine + theirs).sortedByDescending { it.edited }.distinctBy { it.id }

/** A locked note is found by its title only, so a search can't reveal what is in it. */
fun findNotes(notes: List<Note>, query: String) =
    notes.filter { (if (it.locked) it.title else it.text).contains(query.trim(), ignoreCase = true) }

enum class NoteAge(private val english: String) {
    PINNED("Pinned"), TODAY("Today"), WEEK("This week"), OLDER("Earlier");

    val label get() = t(english)
}

/** Keeps the order the notes come in. */
fun byAge(notes: List<Note>, today: LocalDate, zone: ZoneId): List<Pair<NoteAge, List<Note>>> = notes.groupBy {
    val day = Instant.ofEpochMilli(it.edited).atZone(zone).toLocalDate()
    when {
        it.pinned && it.deleted == null -> NoteAge.PINNED
        !day.isBefore(today) -> NoteAge.TODAY
        day.isAfter(today.minusDays(7)) -> NoteAge.WEEK
        else -> NoteAge.OLDER
    }
}.toList().sortedBy { it.first }
