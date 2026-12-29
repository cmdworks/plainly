package dev.plainly.launcher.files

import dev.plainly.launcher.ui.t
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.nio.file.Files
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream

/*
 * Plain file work. Nothing here ever replaces an existing file. [alive] is asked along the way;
 * once it says false the work stops with an exception and what was half made is removed.
 */

enum class SortBy(private val english: String) {
    NAME("Sort by name"), DATE("Sort by date"), SIZE("Sort by size");

    val label get() = t(english)
}

class Stopped : IOException("Stopped")
class NoSpace : IOException(t("There isn't enough free space."))

/** Folders first. Null if Android won't show this folder. */
fun listFolder(folder: File, sort: SortBy): List<File>? {
    class Row(val file: File, val isFolder: Boolean, val date: Long, val size: Long)
    val byName = compareBy<Row, String>(String.CASE_INSENSITIVE_ORDER) { it.file.name }
    val order = when (sort) {
        SortBy.NAME -> byName
        SortBy.DATE -> compareByDescending<Row> { it.date }.then(byName)
        SortBy.SIZE -> compareByDescending<Row> { it.size }.then(byName)
    }
    return folder.listFiles()?.filterNot { it.name.startsWith(".") }
        // Read once: asking again while sorting could give different answers.
        ?.map { file -> file.isDirectory.let { Row(file, it, file.lastModified(), if (it) 0 else file.length()) } }
        ?.sortedWith(compareByDescending<Row> { it.isFolder }.then(order))?.map { it.file }
}

fun search(folder: File, query: String, most: Int = 300, foldersToo: Boolean = true, alive: () -> Boolean): List<File> {
    val wanted = query.trim()
    if (wanted.isEmpty()) return emptyList()
    return folder.walkTopDown().onEnter { alive() && (it == folder || !it.name.startsWith(".")) }
        .filter { it != folder && !it.name.startsWith(".") && it.name.contains(wanted, ignoreCase = true) && (foldersToo || it.isFile) }
        .take(most).toList()
}

fun validName(name: String) =
    name.isNotBlank() && name != "." && name != ".." && name.none { it == '/' || it == '\u0000' } && name.toByteArray().size <= 255

/** The name itself, or "name (2)" and so on if it is taken. */
private fun freeSpot(folder: File, name: String): File {
    val first = File(folder, name)
    if (!first.exists()) return first
    val dot = name.lastIndexOf('.').takeIf { it > 0 } ?: name.length
    return generateSequence(2) { it + 1 }.map { File(folder, "${name.take(dot)} ($it)${name.drop(dot)}") }.first { !it.exists() }
}

private fun File.holds(other: File) = other.canonicalFile.toPath().startsWith(canonicalFile.toPath())

fun sizeOf(files: List<File>, alive: () -> Boolean) = files.sumOf { top ->
    top.walkTopDown().onEnter { alive() || throw Stopped() }.filter { it.isFile }.sumOf { it.length() }
}

private fun checkFits(files: List<File>, folder: File, alive: () -> Boolean) {
    files.forEach { if (it.isDirectory && it.holds(folder)) throw IOException(t("A folder can't be put inside itself.")) }
    if (sizeOf(files, alive) > folder.usableSpace) throw NoSpace()
}

private fun InputStream.pour(to: java.io.OutputStream, alive: () -> Boolean, onBytes: (Int) -> Unit = {}) {
    val part = ByteArray(256 * 1024)
    while (true) {
        if (!alive()) throw Stopped()
        val count = read(part)
        if (count < 0) return
        onBytes(count)
        to.write(part, 0, count)
    }
}

/** Runs [make], removing [target] again if it fails. [target] must be new. */
private fun <T> making(target: File, make: () -> T): T = try {
    make()
} catch (e: Exception) {
    target.deleteRecursively()
    throw e
}

private fun copyTree(from: File, to: File, alive: () -> Boolean) {
    if (!alive()) throw Stopped()
    if (from.isDirectory) {
        if (!to.mkdir()) throw IOException(t("The folder “%s” could not be made.", to.name))
        val inside = from.listFiles() ?: throw IOException(t("“%s” could not be read.", from.name))
        inside.forEach { copyTree(it, File(to, it.name), alive) }
    } else {
        from.inputStream().use { input ->
            to.outputStream().use { output -> input.pour(output, alive); output.fd.sync() }
        }
        if (to.length() != from.length()) throw IOException(t("“%s” changed while it was being copied.", from.name))
    }
    to.setLastModified(from.lastModified())
}

fun copyInto(files: List<File>, folder: File, alive: () -> Boolean) {
    checkFits(files, folder, alive)
    files.forEach { from -> freeSpot(folder, from.name).let { to -> making(to) { copyTree(from, to, alive) } } }
}

fun moveInto(files: List<File>, folder: File, alive: () -> Boolean) {
    files.forEach { if (it.isDirectory && it.holds(folder)) throw IOException(t("A folder can't be put inside itself.")) }
    files.filter { it.parentFile?.canonicalFile != folder.canonicalFile }.forEach { from ->
        if (!alive()) throw Stopped()
        val to = freeSpot(folder, from.name)
        if (from.renameTo(to)) return@forEach
        // Another storage, such as a memory card: the original goes only after a full copy.
        checkFits(listOf(from), folder, alive)
        making(to) { copyTree(from, to, alive) }
        if (!from.deleteRecursively()) throw IOException(t("“%s” was copied, but the original could not be removed.", from.name))
    }
}

fun rename(file: File, name: String): File {
    if (!validName(name)) throw IOException(t("That name can't be used."))
    val to = File(file.parentFile, name)
    if (to.exists() && !Files.isSameFile(to.toPath(), file.toPath())) throw IOException(t("“%s” is already here.", name))
    if (!file.renameTo(to)) throw IOException(t("“%s” could not be renamed.", file.name))
    return to
}

fun newFolder(folder: File, name: String): File {
    if (!validName(name)) throw IOException(t("That name can't be used."))
    val made = File(folder, name)
    if (made.exists()) throw IOException(t("“%s” is already here.", name))
    if (!made.mkdir()) throw IOException(t("A folder could not be made here."))
    return made
}

fun deleteAll(files: List<File>, alive: () -> Boolean) = files.forEach {
    if (!alive()) throw Stopped()
    if (!it.deleteRecursively()) throw IOException(t("“%s” could not be fully deleted.", it.name))
}

fun zipInto(files: List<File>, folder: File, name: String, alive: () -> Boolean): File {
    val zip = freeSpot(folder, "$name.zip")
    return making(zip) {
        ZipOutputStream(zip.outputStream().buffered()).use { out ->
            fun add(file: File, path: String) {
                if (!alive()) throw Stopped()
                if (file.isDirectory) {
                    out.putNextEntry(ZipEntry("$path/"))
                    (file.listFiles() ?: throw IOException(t("“%s” could not be read.", file.name))).forEach { add(it, "$path/${it.name}") }
                } else {
                    out.putNextEntry(ZipEntry(path).apply { time = file.lastModified() })
                    file.inputStream().use { it.pour(out, alive) }
                }
            }
            files.forEach { add(it, it.name) }
        }
        zip
    }
}

/** Unpacks into a new folder beside the zip. */
fun unzip(zip: File, alive: () -> Boolean): File {
    val folder = freeSpot(zip.parentFile!!, zip.nameWithoutExtension)
    // Old zips have names in other alphabets, which reading as UTF-8 refuses.
    val source = try { ZipFile(zip) } catch (e: IllegalArgumentException) { ZipFile(zip, Charsets.ISO_8859_1) }
    return making(folder) {
        if (!folder.mkdir()) throw IOException(t("A folder could not be made here."))
        val inside = folder.canonicalFile.toPath()
        // A small zip can hold far more than it says; stop before the phone is full.
        var room = folder.usableSpace - 200_000_000
        source.use {
            for (entry in it.entries()) {
                if (!alive()) throw Stopped()
                val to = File(folder, entry.name).canonicalFile
                if (!to.toPath().startsWith(inside)) throw IOException(t("This zip is not safe to open."))
                if (entry.isDirectory) { to.mkdirs(); continue }
                to.parentFile?.mkdirs()
                it.getInputStream(entry).use { input ->
                    to.outputStream().use { out -> input.pour(out, alive) { count -> room -= count; if (room < 0) throw NoSpace() } }
                }
            }
        }
        folder
    }
}

private val KINDS = mapOf(
    "Photos" to "jpg jpeg png gif webp heic heif bmp dng avif",
    "Videos" to "mp4 mkv webm mov avi 3gp m4v ts",
    "Audio" to "mp3 m4a aac ogg opus wav flac amr",
    "Documents" to "pdf doc docx xls xlsx ppt pptx txt csv epub md odt rtf",
    "Zips and apps" to "zip rar 7z tar gz apk apks xapk",
).flatMap { (kind, endings) -> endings.split(" ").map { it to kind } }.toMap()

data class Usage(val kinds: Map<String, Long>, val largest: List<File>)

fun usage(folder: File, alive: () -> Boolean): Usage {
    val kinds = sortedMapOf<String, Long>()
    val largest = java.util.PriorityQueue<Pair<Long, File>>(compareBy { it.first })
    folder.walkTopDown().onEnter { alive() || throw Stopped() }.filter { it.isFile }.forEach {
        val size = it.length()
        kinds.merge(KINDS[it.extension.lowercase()] ?: t("Other"), size, Long::plus)
        largest += size to it
        if (largest.size > 20) largest.poll()
    }
    return Usage(kinds.toList().sortedByDescending { it.second }.toMap(), largest.sortedByDescending { it.first }.map { it.second })
}
