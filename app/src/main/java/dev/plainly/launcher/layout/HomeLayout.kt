package dev.plainly.launcher.layout

import dev.plainly.launcher.ui.t
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.getValue
import kotlinx.serialization.Serializable

const val LAYOUT_VERSION = 1
const val DOCK_SIZE = 4
private const val PERSON = "person:"
private const val WIDGET = "widget:"
private const val FOLDER = "folder:"

fun isFolder(key: String) = key.startsWith(FOLDER)

fun isWidget(key: String) = key.startsWith(WIDGET)

fun isPerson(key: String) = key.startsWith(PERSON)

enum class IconSize(private val english: String, val dp: Int) {
    SMALL("Small", 52), MEDIUM("Medium", 60), LARGE("Large", 64);

    val label get() = t(english)
}

/** How icons sit on home. */
@Serializable
data class HomeLook(
    val size: IconSize = IconSize.MEDIUM, val columns: Int = 4, val names: Boolean = true,
    /** Every icon in the chosen colour. */
    val oneColour: Boolean = false,
)

/** Chosen in Settings; the launcher's state sets it when it loads. */
var homeLook by mutableStateOf(HomeLook())

/** Someone to call or write to from home, as picked from the contacts. */
@Serializable
data class Person(val name: String, val number: String)

enum class WidgetKind { CLOCK, BATTERY, PHOTO, APP, WORLD, NOTE, ALARM, CALENDAR }

/** Two rows high, and either half or all of the screen wide. */
@Serializable
data class Widget(val kind: WidgetKind, val wide: Boolean = false, val appWidgetId: Int? = null)

/** Where an item sits on a page, in grid cells. */
data class Placed(val key: String, val column: Int, val row: Int, val width: Int, val height: Int)

/** Each item takes the first place it fits, row by row. Items that don't fit in [capacity] cells are left out. */
fun arrange(page: List<String>, widgets: Map<String, Widget>, capacity: Int): List<Placed> {
    val used = mutableSetOf<Int>()
    return page.mapNotNull { key ->
        val widget = widgets[key]
        val width = if (widget == null) 1 else if (widget.wide) homeLook.columns else homeLook.columns / 2
        val height = if (widget == null) 1 else 2
        fun cells(at: Int) = (0 until height).flatMap { y -> (0 until width).map { x -> at + y * homeLook.columns + x } }
        val start = (0 until capacity).firstOrNull { at ->
            at % homeLook.columns + width <= homeLook.columns && cells(at).all { it < capacity && it !in used }
        } ?: return@mapNotNull null
        used += cells(start)
        Placed(key, start % homeLook.columns, start / homeLook.columns, width, height)
    }
}

@Serializable
data class Folder(val name: String = "Folder", val apps: List<String>)

/** What is on the home screen, by app key. There is always at least one page. */
@Serializable
data class HomeLayout(
    val version: Int = LAYOUT_VERSION,
    val pages: List<List<String>> = listOf(emptyList()),
    val dock: List<String> = emptyList(),
    val folders: Map<String, Folder> = emptyMap(),
    val widgets: Map<String, Widget> = emptyMap(),
    val people: Map<String, Person> = emptyMap(),
) {
    fun contains(key: String) = key in dock || pages.any { key in it } || folders.values.any { key in it.apps }

    /** Drops one icon onto another: into the folder, or a new folder where the target was. */
    fun merge(key: String, target: String): HomeLayout {
        if (key == target || isFolder(key) || isWidget(key) || isWidget(target) || isPerson(key) || isPerson(target) || !contains(target)) return this
        val id = if (isFolder(target)) target
        else FOLDER + (generateSequence(1) { it + 1 }.first { "$FOLDER$it" !in folders })
        val folder = folders[id] ?: Folder(t("Folder"), listOf(target))
        fun List<String>.placed() = filter { it != key }.map { if (it == target) id else it }
        return copy(
            pages = tidy(pages.map { it.placed() }), dock = dock.placed(),
            folders = folders + (id to folder.copy(apps = folder.apps - key + key)),
        ).collapse()
    }

    fun takeOut(id: String, key: String): HomeLayout {
        val folder = folders[id] ?: return this
        return copy(folders = folders + (id to folder.copy(apps = folder.apps - key))).collapse().add(key)
    }

    fun rename(id: String, name: String): HomeLayout {
        val folder = folders[id] ?: return this
        return copy(folders = folders + (id to folder.copy(name = name)))
    }

    /** Puts a folder's apps back where the folder was; in a full dock the rest go to the pages. */
    fun ungroup(id: String): HomeLayout {
        val apps = folders[id]?.apps ?: return this
        fun List<String>.spread() = flatMap { if (it == id) apps else listOf(it) }
        val wide = dock.spread()
        val next = copy(pages = pages.map { it.spread() }, dock = wide.take(DOCK_SIZE), folders = folders - id)
        return wide.drop(DOCK_SIZE).fold(next) { layout, key -> layout.add(key) }
    }

    /** A folder needs two apps: with one it becomes that app, with none it goes. */
    private fun collapse(): HomeLayout {
        val small = folders.filter { it.value.apps.size < 2 }
        if (small.isEmpty()) return this
        fun List<String>.replaced() = flatMap { small[it]?.apps ?: listOf(it) }
        return copy(
            pages = tidy(pages.map { it.replaced() }), dock = dock.replaced(), folders = folders - small.keys,
        )
    }

    private fun fits(page: List<String>, perPage: Int) =
        arrange(page, widgets, perPage).size == page.size

    fun add(key: String, perPage: Int = 24): HomeLayout {
        if (contains(key)) return this
        val free = pages.indexOfFirst { fits(it + key, perPage) }
        val next = if (free < 0) pages + listOf(listOf(key))
        else pages.mapIndexed { i, page -> if (i == free) page + key else page }
        return copy(pages = next)
    }

    fun addWidget(widget: Widget, perPage: Int = 24): HomeLayout {
        val key = WIDGET + (generateSequence(1) { it + 1 }.first { "$WIDGET$it" !in widgets })
        return copy(widgets = widgets + (key to widget)).add(key, perPage)
    }

    fun addPerson(person: Person): HomeLayout {
        if (person in people.values) return this
        val key = PERSON + (generateSequence(1) { it + 1 }.first { "$PERSON$it" !in people })
        return copy(people = people + (key to person)).add(key)
    }

    fun resize(key: String): HomeLayout {
        val widget = widgets[key] ?: return this
        return copy(widgets = widgets + (key to widget.copy(wide = !widget.wide)))
    }

    fun remove(key: String) = copy(
        pages = tidy(pages.map { it - key }), dock = dock - key,
        widgets = widgets - key, people = people - key,
        folders = (folders - key).mapValues { (_, folder) -> folder.copy(apps = folder.apps - key) },
    ).collapse()

    /** [index] is the grid cell the icon was dropped on. */
    fun move(key: String, page: Int, index: Int, perPage: Int = 24): HomeLayout {
        val next = pages.map { (it - key).toMutableList() }.toMutableList()
        val target = page.coerceIn(0, next.size)
        if (target == next.size) next.add(mutableListOf())
        // Before the first item that starts at or after that cell.
        val starts = arrange(next[target], widgets, (next[target].size + 1) * 8)
        next[target].add(starts.count { it.row * homeLook.columns + it.column < index }, key)
        return copy(pages = tidy(next), dock = dock - key).repack(perPage)
    }

    /** Spills pages that hold more than fit on screen onto the following pages. */
    fun repack(perPage: Int): HomeLayout {
        if (pages.all { fits(it, perPage) }) return this
        val next = mutableListOf<List<String>>()
        var carry = emptyList<String>()
        fun place(items: List<String>) {
            val placed = arrange(items, widgets, perPage).map { it.key }.toSet()
            // A screen too small for an item at all must not loop for ever.
            val here = items.filter { it in placed }.ifEmpty { items.take(1) }
            next.add(here)
            carry = items - here.toSet()
        }
        pages.forEach { place(carry + it) }
        while (carry.isNotEmpty()) place(carry)
        return copy(pages = tidy(next))
    }

    fun moveToDock(key: String, index: Int): HomeLayout {
        val others = dock - key
        if (others.size >= DOCK_SIZE || isWidget(key)) return this
        val next = others.toMutableList().apply { add(index.coerceIn(0, size), key) }
        return copy(pages = tidy(pages.map { it - key }), dock = next)
    }

    fun prune(installed: Set<String>): HomeLayout {
        val left = folders.mapValues { (_, folder) -> folder.copy(apps = folder.apps.filter { it in installed }) }
        fun keep(key: String) = when {
            isFolder(key) -> key in left
            isWidget(key) -> key in widgets
            isPerson(key) -> key in people
            else -> key in installed
        }
        return copy(
            pages = tidy(pages.map { page -> page.filter(::keep) }), dock = dock.filter(::keep), folders = left,
        ).collapse()
    }

    private fun tidy(pages: List<List<String>>) =
        pages.filter { it.isNotEmpty() }.ifEmpty { listOf(emptyList()) }
}
