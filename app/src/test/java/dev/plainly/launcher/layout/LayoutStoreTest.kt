package dev.plainly.launcher.layout

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class LayoutStoreTest {
    @get:Rule val tmp = TemporaryFolder()
    private fun file() = File(tmp.root, "layout.json")

    @Test fun missingFileGivesDefault() = assertEquals(HomeLayout(), LayoutStore(file()).load())

    @Test fun corruptFileGivesDefaultAndIsKept() {
        file().writeText("{\"pages\":[[")
        assertEquals(HomeLayout(), LayoutStore(file()).load())
        assertTrue(File(tmp.root, "layout.json.bad").exists())
    }

    @Test fun newerVersionIsNotOverwritten() {
        file().writeText("{\"version\":99}")
        assertEquals(HomeLayout(), LayoutStore(file()).load())
        assertEquals("{\"version\":99}", File(tmp.root, "layout.json.bad").readText())
    }

    @Test fun savedLayoutLoadsBack() {
        val store = LayoutStore(file())
        store.save(HomeLayout().add("a"))
        store.save(HomeLayout().add("a").add("b"))
        assertEquals(HomeLayout().add("a").add("b"), store.load())
    }
}
