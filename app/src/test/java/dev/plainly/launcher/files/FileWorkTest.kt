package dev.plainly.launcher.files

import org.junit.Assert.*
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.IOException
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class FileWorkTest {
    @get:Rule val temp = TemporaryFolder()
    private val root get() = temp.root
    private val always = { true }

    private fun file(path: String, text: String = path) = File(root, path).apply { parentFile!!.mkdirs(); writeText(text) }

    @Before fun fill() { file("docs/b.txt"); file("docs/a.txt", "aaaaaaaaaaaaaaaaaaaaaaaa"); file("docs/deep/c.txt"); file("docs/.secret"); File(root, "other").mkdirs() }

    @Test fun foldersFirstThenSorted() {
        val docs = File(root, "docs")
        assertEquals(listOf("deep", "a.txt", "b.txt"), listFolder(docs, SortBy.NAME)!!.map { it.name })
        File(docs, "b.txt").setLastModified(5_000_000_000_000)
        assertEquals(listOf("deep", "b.txt", "a.txt"), listFolder(docs, SortBy.DATE)!!.map { it.name })
        assertEquals(listOf("deep", "a.txt", "b.txt"), listFolder(docs, SortBy.SIZE)!!.map { it.name })
        assertNull(listFolder(File(root, "missing"), SortBy.NAME))
    }

    @Test fun searchLooksInside() = assertEquals(listOf("c.txt"), search(root, "C.T", alive = always).map { it.name })

    @Test fun nothingIsEverOverwritten() {
        file("other/b.txt", "mine")
        copyInto(listOf(File(root, "docs/b.txt")), File(root, "other"), always)
        assertEquals("mine", File(root, "other/b.txt").readText())
        assertEquals("docs/b.txt", File(root, "other/b (2).txt").readText())
        moveInto(listOf(File(root, "docs/b.txt")), File(root, "other"), always)
        assertEquals("docs/b.txt", File(root, "other/b (3).txt").readText())
        assertFalse(File(root, "docs/b.txt").exists())
    }

    @Test fun wholeFoldersAreCopiedWithHiddenFiles() {
        copyInto(listOf(File(root, "docs")), File(root, "other"), always)
        assertEquals("docs/deep/c.txt", File(root, "other/docs/deep/c.txt").readText())
        assertTrue(File(root, "other/docs/.secret").exists())
        assertTrue(File(root, "docs/deep/c.txt").exists())
    }

    @Test fun aFolderCannotGoInsideItself() {
        val docs = File(root, "docs")
        assertThrows(IOException::class.java) { moveInto(listOf(docs), File(docs, "deep"), always) }
        assertThrows(IOException::class.java) { copyInto(listOf(docs), docs, always) }
        assertTrue(File(docs, "deep/c.txt").exists())
        // A name that only starts the same is a different folder.
        File(root, "docs2").mkdirs()
        moveInto(listOf(docs), File(root, "docs2"), always)
        assertTrue(File(root, "docs2/docs/deep/c.txt").exists())
    }

    @Test fun movingToWhereItIsChangesNothing() {
        moveInto(listOf(File(root, "docs/b.txt")), File(root, "docs"), always)
        assertEquals(listOf("deep", "a.txt", "b.txt"), listFolder(File(root, "docs"), SortBy.NAME)!!.map { it.name })
    }

    @Test fun stoppingACopyLeavesNoHalfFiles() {
        var steps = 0
        assertThrows(IOException::class.java) { copyInto(listOf(File(root, "docs")), File(root, "other")) { steps++ < 2 } }
        assertEquals(0, File(root, "other").list()!!.size)
        assertTrue(File(root, "docs/a.txt").exists())
    }

    @Test fun names() {
        listOf("", " ", ".", "..", "a/b", "a\u0000b", "x".repeat(300)).forEach { assertFalse(it, validName(it)) }
        assertTrue(validName("Holiday (2).tar.gz"))
        val b = File(root, "docs/b.txt")
        assertThrows(IOException::class.java) { rename(b, "a.txt") }
        assertEquals("aaaaaaaaaaaaaaaaaaaaaaaa", File(root, "docs/a.txt").readText())
        // Only the capitals change: some storage sees that as the same name.
        assertTrue(rename(b, "B.txt").exists())
        assertThrows(IOException::class.java) { rename(File(root, "docs/B.txt"), "../out.txt") }
    }

    @Test fun renamingNeverReplacesAFileThatDiffersOnlyInCapitals() {
        file("docs/A.txt", "other")
        assertThrows(IOException::class.java) { rename(File(root, "docs/a.txt"), "A.txt") }
        assertEquals("other", File(root, "docs/A.txt").readText())
    }

    @Test fun zipAndBack() {
        val zip = zipInto(listOf(File(root, "docs"), file("one.txt")), File(root, "other"), "Things", always)
        assertEquals("Things.zip", zip.name)
        val out = unzip(zip, always)
        assertEquals("Things", out.name)
        assertEquals("docs/deep/c.txt", File(out, "docs/deep/c.txt").readText())
        assertEquals("one.txt", File(out, "one.txt").readText())
    }

    @Test fun aZipCannotWriteOutsideItsFolder() {
        val zip = File(root, "other/evil.zip")
        ZipOutputStream(zip.outputStream()).use { it.putNextEntry(ZipEntry("../../evil.txt")); it.write(1) }
        assertThrows(IOException::class.java) { unzip(zip, always) }
        assertFalse(File(root, "evil.txt").exists())
        assertEquals(listOf("evil.zip"), File(root, "other").list()!!.toList())
    }

    @Test fun deleting() {
        deleteAll(listOf(File(root, "docs")), always)
        assertFalse(File(root, "docs").exists())
        assertTrue(File(root, "other").exists())
    }

    @Test fun whatUsesStorage() {
        file("p.JPG", "12345"); file("v.mp4", "123")
        val use = usage(root, always)
        assertEquals(5L, use.kinds["Photos"]); assertEquals(3L, use.kinds["Videos"])
        assertEquals("a.txt", use.largest.first().name)
    }
}
