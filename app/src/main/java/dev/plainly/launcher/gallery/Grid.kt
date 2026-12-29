package dev.plainly.launcher.gallery

import dev.plainly.launcher.ui.wordsLocale
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/** The grid's four sizes, large pictures first. */
const val NORMAL_SIZE = 1
const val SMALLEST_SIZE = 3

/** Pictures in a row, where [base] is what fits at the normal size. */
fun columns(level: Int, base: Int) = when (level) {
    0 -> base - 1
    NORMAL_SIZE -> base
    2 -> base + 2
    else -> base + 6
}

fun byMonth(items: List<MediaItem>, zone: ZoneId): List<Pair<LocalDate, List<MediaItem>>> =
    newestFirst(items).groupBy { Instant.ofEpochMilli(it.taken).atZone(zone).toLocalDate().withDayOfMonth(1) }.toList()

fun monthLabel(month: LocalDate, today: LocalDate, locale: Locale = wordsLocale()): String =
    DateTimeFormatter.ofPattern(if (month.year == today.year) "MMMM" else "MMMM yyyy", locale).format(month)

/** [before] plus everything from [from] to [to], whichever comes first in [order]. */
fun dragged(before: Set<Long>, order: List<Long>, from: Long, to: Long): Set<Long> {
    val a = order.indexOf(from)
    val b = order.indexOf(to)
    return if (a < 0 || b < 0) before else before + order.subList(minOf(a, b), maxOf(a, b) + 1)
}

/** An album that pictures can be put into. */
data class Target(val name: String, val folder: String)

/** Android lets photos and videos live only in DCIM or Pictures. Two folders of one name: the newest wins. */
fun targets(items: List<MediaItem>): List<Target> = newestFirst(items)
    .filter { !it.trashed && (it.folder.startsWith("DCIM/") || it.folder.startsWith("Pictures/")) }
    .distinctBy { it.album }.map { Target(it.album, it.folder) }

fun newTarget(name: String) = Target(name, "Pictures/$name/")

/** One place in the grid: a heading, the large opening of a day, or a single picture. */
sealed interface Cell {
    val key: Any
    val media: List<MediaItem>
}

data class Head(val date: LocalDate, override val media: List<MediaItem>) : Cell {
    override val key get() = date.toString()
}

data class Big(override val media: List<MediaItem>, val bigFirst: Boolean) : Cell {
    override val key get() = "opening ${media.first().id}"
}

data class One(val item: MediaItem) : Cell {
    override val key get() = item.id
    override val media get() = listOf(item)
}

/** With [opening], a day of three or more starts with one large picture and two beside it, now left, now right. */
fun cells(groups: List<Pair<LocalDate, List<MediaItem>>>, opening: Boolean): List<Cell> =
    groups.flatMapIndexed { index, (date, media) ->
        val big = if (opening && media.size >= 3) media.take(3) else emptyList()
        listOf(Head(date, media)) + listOfNotNull(big.takeIf { it.isNotEmpty() }?.let { Big(it, index % 2 == 0) }) +
            media.drop(big.size).map(::One)
    }
