package dev.plainly.launcher.layout

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FolderTest {
    private val home = HomeLayout(pages = listOf(listOf("a", "b", "c")), dock = listOf("d", "e"))

    private fun folderOf(l: HomeLayout) = l.folders.keys.single()

    @Test fun droppingOneIconOnAnotherMakesAFolderWhereTheTargetWas() {
        val l = home.merge("c", "a")
        val f = folderOf(l)
        assertEquals(listOf(listOf(f, "b")), l.pages)
        assertEquals(listOf("a", "c"), l.folders.getValue(f).apps)
        assertTrue(l.contains("c"))
    }

    @Test fun moreAppsCanBeAddedAndDockFoldersWork() {
        val l = home.merge("a", "d").let { it.merge("b", folderOf(it)) }
        val f = folderOf(l)
        assertEquals(listOf(f, "e"), l.dock)
        assertEquals(listOf("d", "a", "b"), l.folders.getValue(f).apps)
        assertEquals(listOf(listOf("c")), l.pages)
    }

    @Test fun aFolderCannotGoInsideAFolder() {
        val l = home.merge("b", "a")
        assertEquals(l, l.merge(folderOf(l), "c"))
    }

    @Test fun takingTheSecondLastAppOutLeavesAPlainApp() {
        val l = home.merge("c", "a").let { it.takeOut(folderOf(it), "c") }
        assertEquals(emptyMap<String, Folder>(), l.folders)
        assertEquals(listOf(listOf("a", "b", "c")), l.pages)
    }

    @Test fun uninstalledAppsLeaveFolders() {
        val l = home.merge("c", "a").prune(setOf("a", "b", "d", "e"))
        assertEquals(listOf(listOf("a", "b")), l.pages)
        assertEquals(emptyMap<String, Folder>(), l.folders)
    }

    @Test fun ungroupingSpreadsTheAppsBackOntoHome() {
        val l = home.merge("c", "a").let { it.ungroup(folderOf(it)) }
        assertEquals(listOf(listOf("a", "c", "b")), l.pages)
    }

    @Test fun foldersCanBeRenamed() {
        val l = home.merge("c", "a").let { it.rename(folderOf(it), "Work") }
        assertEquals("Work", l.folders.values.single().name)
    }
}
