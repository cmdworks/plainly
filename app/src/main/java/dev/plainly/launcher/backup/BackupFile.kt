package dev.plainly.launcher.backup

import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

private const val SETUP = "backup.json"
private const val PHOTOS = "photos/"
private const val MAX_SETUP = 10_000_000
private const val MAX_PHOTO = 20_000_000
private const val MAX_PHOTOS = 2_000
/** Also what keeps a name from a file pointing outside the photo folder. */
private val photoName = Regex("[0-9-]+\\.jpg")

/** One zip: the setup, and the photos its notes use. */
fun writeBackupFile(out: OutputStream, backup: Backup, photos: File) = ZipOutputStream(out).use { zip ->
    zip.putNextEntry(ZipEntry(SETUP))
    zip.write(backup.encode().toByteArray())
    backup.notes.flatMap { it.photos }.distinct().forEach { name ->
        val file = File(photos, name)
        if (!file.exists()) return@forEach
        zip.putNextEntry(ZipEntry(PHOTOS + name))
        file.inputStream().use { it.copyTo(zip) }
    }
}

/** Reads a backup, putting its photos in [staged]. Backups from before 0.9 are the setup alone. */
fun readBackupFile(input: InputStream, staged: File): Backup.Read {
    staged.deleteRecursively()
    staged.mkdirs()
    val source = BufferedInputStream(input)
    source.mark(2)
    val zipped = source.read() == 'P'.code && source.read() == 'K'.code
    source.reset()
    if (!zipped) return decode(source.limited(MAX_SETUP))

    var read: Backup.Read = Backup.Read.NotABackup
    var count = 0
    val zip = ZipInputStream(source)
    while (true) {
        val name = (zip.nextEntry ?: break).name
        if (name == SETUP) read = decode(zip.limited(MAX_SETUP))
        else if (name.startsWith(PHOTOS) && photoName.matches(name.removePrefix(PHOTOS)) && count++ < MAX_PHOTOS) {
            zip.limited(MAX_PHOTO)?.let { File(staged, name.removePrefix(PHOTOS)).writeBytes(it) }
        }
    }
    return read
}

private fun decode(bytes: ByteArray?): Backup.Read {
    val read = Backup.decode(String(bytes ?: return Backup.Read.NotABackup))
    if (read !is Backup.Read.Ok) return read
    return Backup.Read.Ok(
        read.backup.copy(notes = read.backup.notes.map { note -> note.copy(photos = note.photos.filter(photoName::matches)) }),
    )
}

/** Everything up to [max] bytes, or null if there is more: don't load whatever large file was picked. */
private fun InputStream.limited(max: Int): ByteArray? {
    val out = ByteArrayOutputStream()
    val part = ByteArray(16 * 1024)
    while (true) {
        val count = read(part)
        if (count < 0) return out.toByteArray()
        if (out.size() + count > max) return null
        out.write(part, 0, count)
    }
}
