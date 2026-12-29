package dev.plainly.launcher.layout

import org.junit.Assert.assertEquals
import org.junit.Test

class WidgetLayoutTest {
    private val small = Widget(WidgetKind.BATTERY, wide = false)
    private val wide = Widget(WidgetKind.CLOCK, wide = true)

    private fun cells(l: HomeLayout, capacity: Int = 24) =
        arrange(l.pages[0], l.widgets, capacity).associate { it.key to (it.column to it.row) }

    @Test fun iconsFlowAroundAWidget() {
        val l = HomeLayout(pages = listOf(listOf("widget:1", "a", "b", "c")), widgets = mapOf("widget:1" to small))
        assertEquals(mapOf("widget:1" to (0 to 0), "a" to (2 to 0), "b" to (3 to 0), "c" to (2 to 1)), cells(l))
    }

    @Test fun addingAWidgetUsesTheFirstPageWithRoom() {
        val full = HomeLayout(pages = listOf(List(16) { "a$it" }))
        val l = full.addWidget(wide, perPage = 24)
        assertEquals(1, l.pages.size)
        val more = l.addWidget(wide, perPage = 24)
        assertEquals(listOf("widget:2"), more.pages[1])
    }

    @Test fun aWidgetPushesWhatNoLongerFitsToTheNextPage() {
        val l = HomeLayout(pages = listOf(List(12) { "a$it" })).addWidget(wide, perPage = 24)
            .repack(perPage = 12)
        assertEquals(listOf("widget:1"), l.pages[1])
        assertEquals(12, l.pages[0].size)
    }

    @Test fun droppingByCellPutsAnIconBesideAWidget() {
        val l = HomeLayout(pages = listOf(listOf("widget:1", "a", "b")), widgets = mapOf("widget:1" to small))
        // Cell 2 is the first free one beside the widget.
        assertEquals(listOf("widget:1", "b", "a"), l.move("b", page = 0, index = 2).pages[0])
    }

    @Test fun widgetsStayOffTheDockAndOutOfFolders() {
        val l = HomeLayout(pages = listOf(listOf("widget:1", "a")), widgets = mapOf("widget:1" to small))
        assertEquals(l, l.moveToDock("widget:1", 0))
        assertEquals(l, l.merge("widget:1", "a"))
        assertEquals(l, l.merge("a", "widget:1"))
    }

    @Test fun removingForgetsTheWidgetAndPruningKeepsIt() {
        val l = HomeLayout(pages = listOf(listOf("widget:1", "a")), widgets = mapOf("widget:1" to small))
        assertEquals(l, l.prune(setOf("a")))
        assertEquals(emptyMap<String, Widget>(), l.remove("widget:1").widgets)
    }

    @Test fun resizing() {
        val l = HomeLayout(pages = listOf(listOf("widget:1")), widgets = mapOf("widget:1" to small))
        assertEquals(true, l.resize("widget:1").widgets.getValue("widget:1").wide)
    }
}
