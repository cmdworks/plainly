package dev.plainly.launcher.gallery

import dev.plainly.launcher.ui.t
import dev.plainly.launcher.ui.wordsLocale
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/** A photo or video on the phone. [taken] is in milliseconds. */
data class MediaItem(
    val id: Long, val taken: Long, val album: String, val video: Boolean,
    val favourite: Boolean = false, val trashed: Boolean = false,
    /** In bytes. */
    val size: Long = 0,
    /** Where it is, such as "DCIM/Camera/". */
    val folder: String = "",
    /** Where another app keeps it, when it was opened from there and isn't one of the phone's own. */
    val from: String? = null,
)

/** What the screens can do; Android asks the person before anything is changed or removed. */
class GalleryActions(
    val share: (List<MediaItem>) -> Unit = {},
    val trash: (List<MediaItem>) -> Unit = {},
    val restore: (List<MediaItem>) -> Unit = {},
    val deleteForever: (List<MediaItem>) -> Unit = {},
    val favourite: (List<MediaItem>, Boolean) -> Unit = { _, _ -> },
    /** For a video this app can't play. */
    val openElsewhere: (MediaItem) -> Unit = {},
    val edited: () -> Unit = {},
    /** Into the folder given, such as "Pictures/Trip/". */
    val move: (List<MediaItem>, String) -> Unit = { _, _ -> },
    val copy: (List<MediaItem>, String) -> Unit = { _, _ -> },
)

/** Albums of our own. A real folder's name can't have a slash in it. */
const val FAVOURITES = "/favourites"
const val DELETED = "/deleted"

fun albumLabel(name: String) = when (name) {
    FAVOURITES -> t("Favourites")
    DELETED -> t("Recently deleted")
    else -> name
}

data class Album(val name: String, val items: List<MediaItem>)

enum class Access { NONE, PARTIAL, FULL }

fun access(all: Boolean, selected: Boolean) = when {
    all -> Access.FULL
    selected -> Access.PARTIAL
    else -> Access.NONE
}

fun newestFirst(items: List<MediaItem>) = items.sortedByDescending { it.taken }

fun byDay(items: List<MediaItem>, zone: ZoneId): List<Pair<LocalDate, List<MediaItem>>> =
    newestFirst(items).groupBy { Instant.ofEpochMilli(it.taken).atZone(zone).toLocalDate() }.toList()

/** Albums are the phone's folders; the one with the newest item comes first. */
fun albums(items: List<MediaItem>): List<Album> =
    newestFirst(items).partition { it.trashed }.let { (trashed, kept) ->
        listOf(Album(FAVOURITES, kept.filter { it.favourite })).filter { it.items.isNotEmpty() } +
            kept.groupBy { it.album }.map { Album(it.key, it.value) } +
            listOf(Album(DELETED, trashed)).filter { it.items.isNotEmpty() }
    }

fun dayLabel(day: LocalDate, today: LocalDate, locale: Locale = wordsLocale()): String = when (day) {
    today -> t("Today")
    today.minusDays(1) -> t("Yesterday")
    else -> DateTimeFormatter.ofPattern(if (day.year == today.year) "d MMMM" else "d MMMM yyyy", locale).format(day)
}
