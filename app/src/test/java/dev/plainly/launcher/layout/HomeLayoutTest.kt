package dev.plainly.launcher.layout

import org.junit.Assert.assertEquals
import org.junit.Test

class HomeLayoutTest {
    @Test fun addingTwiceKeepsOne() =
        assertEquals(listOf(listOf("a")), HomeLayout().add("a").add("a").pages)

    @Test fun addingADockedAppDoesNothing() {
        val l = HomeLayout().moveToDock("a", 0)
        assertEquals(l, l.add("a"))
    }

    @Test fun fullPageOverflowsToNewPage() = assertEquals(
        listOf(listOf("a"), listOf("b")),
        HomeLayout().add("a", perPage = 1).add("b", perPage = 1).pages,
    )

    @Test fun removingLastAppKeepsOnePage() =
        assertEquals(HomeLayout(), HomeLayout().add("a").remove("a"))

    @Test fun moveReordersWithinPage() = assertEquals(
        listOf(listOf("b", "a")),
        HomeLayout().add("a").add("b").move("b", 0, 0).pages,
    )

    @Test fun moveOutOfRangeGoesToEndOfNewPage() = assertEquals(
        listOf(listOf("b"), listOf("a")),
        HomeLayout().add("a").add("b").move("a", 9, 9).pages,
    )

    @Test fun movingFromDockToPageRemovesFromDock() {
        val l = HomeLayout().moveToDock("a", 0).move("a", 0, 0)
        assertEquals(emptyList<String>(), l.dock)
        assertEquals(listOf(listOf("a")), l.pages)
    }

    @Test fun dockRefusesFifth() {
        val full = listOf("a", "b", "c", "d").foldIndexed(HomeLayout()) { i, l, k -> l.moveToDock(k, i) }
        assertEquals(full, full.moveToDock("e", 0))
    }

    @Test fun pruneRemovesMissingAppsAndEmptyPages() {
        val l = HomeLayout(pages = listOf(listOf("a"), listOf("gone")), dock = listOf("gone2", "a2"))
        assertEquals(HomeLayout(pages = listOf(listOf("a")), dock = listOf("a2")), l.prune(setOf("a", "a2")))
    }

    @Test fun movingIntoAFullPagePushesTheLastAppOn() = assertEquals(
        listOf(listOf("c", "a"), listOf("b")),
        HomeLayout(pages = listOf(listOf("a", "b"), listOf("c"))).move("c", 0, 0, perPage = 2).pages,
    )

    @Test fun repackSpillsOverfullPagesForward() = assertEquals(
        listOf(listOf("a", "b"), listOf("c", "d"), listOf("e")),
        HomeLayout(pages = listOf(listOf("a", "b", "c", "d"), listOf("e"))).repack(2).pages,
    )
}
