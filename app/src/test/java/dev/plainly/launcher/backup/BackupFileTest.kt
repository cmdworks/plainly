package dev.plainly.launcher.backup

import dev.plainly.launcher.layout.HomeLayout
import dev.plainly.launcher.notes.Note
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class BackupFileTest {
    @get:Rule val dir = TemporaryFolder()

    private val backup = Backup(layout = HomeLayout(), notes = listOf(Note(1, "a", 1, photos = listOf("1-2.jpg", "1-3.jpg"))))
    private val staged get() = File(dir.root, "staged")

    private fun zip(vararg entries: Pair<String, String>) = ByteArrayOutputStream().also { out ->
        ZipOutputStream(out).use { zip -> entries.forEach { (n, t) -> zip.putNextEntry(ZipEntry(n)); zip.write(t.toByteArray()) } }
    }.toByteArray().inputStream()

    @Test fun roundTripWithAPhotoMissing() {
        val photos = dir.newFolder("photos")
        File(photos, "1-2.jpg").writeText("x")
        val out = ByteArrayOutputStream()
        writeBackupFile(out, backup, photos)
        assertEquals(Backup.Read.Ok(backup), readBackupFile(out.toByteArray().inputStream(), staged))
        assertEquals(listOf("1-2.jpg"), staged.list()!!.toList())
    }

    @Test fun oldPlainFilesStillRead() =
        assertEquals(Backup.Read.Ok(backup), readBackupFile(backup.encode().byteInputStream(), staged))

    @Test fun namesCannotEscapeTheFolder() {
        readBackupFile(zip("backup.json" to backup.encode(), "photos/../../evil.jpg" to "x", "photos/other.txt" to "x"), staged)
        assertFalse(File(dir.root, "evil.jpg").exists())
        assertFalse(File(dir.root.parentFile, "evil.jpg").exists())
        assertEquals(0, staged.list()!!.size)
    }

    @Test fun otherZipsAreRefused() = assertEquals(Backup.Read.NotABackup, readBackupFile(zip("a.txt" to "x"), staged))
}
