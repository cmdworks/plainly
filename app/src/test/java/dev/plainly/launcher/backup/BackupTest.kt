package dev.plainly.launcher.backup

import dev.plainly.launcher.layout.HomeLayout
import dev.plainly.launcher.layout.Widget
import dev.plainly.launcher.layout.WidgetKind
import org.junit.Assert.assertEquals
import org.junit.Test

class BackupTest {
    private val backup = Backup(
        layout = HomeLayout(pages = listOf(listOf("a/A", "b/B"), listOf("c/C")), dock = listOf("d/D")),
        gestures = mapOf("SWIPE_DOWN" to "drawer"), theme = "DARK", wallpaper = false,
        builtIns = listOf("CALCULATOR"),
    )

    private fun decoded(text: String) = Backup.decode(text)

    @Test fun comesBackAsItWasSaved() = assertEquals(Backup.Read.Ok(backup), decoded(backup.encode()))

    @Test fun otherFilesAreRefused() {
        listOf("", "hello", "{}", "[1]", """{"format":"something-else","version":1}""").forEach {
            assertEquals(it, Backup.Read.NotABackup, decoded(it))
        }
    }

    @Test fun aNewerBackupSaysSo() = assertEquals(
        Backup.Read.TooNew, decoded("""{"format":"plainly-backup","version":99,"layout":{"new":"shape"}}"""),
    )

    @Test fun missingAppsAreLeftOut() {
        val layout = backup.layoutFor(installed = setOf("a/A", "d/D"))
        assertEquals(listOf(listOf("a/A")), layout.pages)
        assertEquals(listOf("d/D"), layout.dock)
    }

    @Test fun aTamperedFileCannotBreakHome() {
        val messy = backup.copy(
            layout = HomeLayout(pages = emptyList(), dock = listOf("a/A", "a/A", "b/B", "c/C", "d/D", "e/E")),
        )
        val layout = messy.layoutFor(setOf("a/A", "b/B", "c/C", "d/D", "e/E"))
        assertEquals(listOf("a/A", "b/B", "c/C", "d/D"), layout.dock)
        assertEquals(1, layout.pages.size)
    }

    @Test fun otherAppsWidgetsCannotBeRestored() {
        val withWidgets = backup.copy(
            layout = HomeLayout(
                pages = listOf(listOf("widget:1", "widget:2", "a/A")),
                widgets = mapOf("widget:1" to Widget(WidgetKind.APP, appWidgetId = 7), "widget:2" to Widget(WidgetKind.CLOCK)),
            ),
        )
        assertEquals(listOf(listOf("widget:2", "a/A")), withWidgets.layoutFor(setOf("a/A")).pages)
    }
}
