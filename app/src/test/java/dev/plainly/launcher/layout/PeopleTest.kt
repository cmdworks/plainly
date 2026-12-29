package dev.plainly.launcher.layout

import dev.plainly.launcher.backup.Backup
import dev.plainly.launcher.ui.initials
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PeopleTest {
    private val mum = Person("Mum", "+91 98765 43210")
    private val layout = HomeLayout(pages = listOf(listOf("a/1", "b/2"))).addPerson(mum)
    private val key = layout.people.keys.single()

    @After fun back() { homeLook = HomeLook() }

    @Test fun aPersonStaysWhenAppsComeAndGo() {
        assertEquals(listOf("a/1", key), layout.prune(setOf("a/1")).pages.single())
        assertEquals(layout, layout.addPerson(mum))
        assertEquals(listOf(key), layout.moveToDock(key, 0).dock)
    }

    @Test fun aPersonNeverGoesIntoAFolder() {
        assertEquals(layout, layout.merge(key, "a/1"))
        assertEquals(layout, layout.merge("a/1", key))
    }

    @Test fun removingAPersonForgetsTheirNumber() = assertTrue(layout.remove(key).people.isEmpty())

    @Test fun aBackupKeepsPeopleButNoneInAFolder() {
        assertEquals(layout, Backup(layout = layout).layoutFor(setOf("a/1", "b/2")))
        val odd = layout.copy(folders = mapOf("folder:1" to Folder(apps = listOf(key, "c/3", "d/4"))), pages = listOf(listOf("folder:1", key)))
        val safe = Backup(layout = odd).layoutFor(setOf("c/3", "d/4"))
        assertEquals(listOf("folder:1", key), safe.pages.single())
        assertEquals(listOf("c/3", "d/4"), safe.folders.values.single().apps)
    }

    @Test fun fiveInARow() {
        homeLook = HomeLook(columns = 5)
        val widgets = mapOf("widget:1" to Widget(WidgetKind.CLOCK), "widget:2" to Widget(WidgetKind.BATTERY), "widget:3" to Widget(WidgetKind.NOTE, wide = true))
        val at = arrange(listOf("widget:1", "widget:2", "a", "b", "widget:3", "c"), widgets, 30).associate { it.key to (it.column to it.row) }
        assertEquals(mapOf("widget:1" to (0 to 0), "widget:2" to (2 to 0), "a" to (4 to 0), "b" to (4 to 1), "widget:3" to (0 to 2), "c" to (0 to 4)), at)
    }

    @Test fun initialsOfAName() {
        assertEquals(listOf("M", "AS", "JD", "?", "अश"), listOf("mum", "Asha R. Singh", "(John) Doe", "+91 98", "अमित शर्मा").map(::initials))
    }
}
