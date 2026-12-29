package dev.plainly.launcher.gesture

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class GesturesTest {
    @Test fun actionsSurviveSaving() {
        listOf(
            GestureAction.None, GestureAction.Search, GestureAction.Drawer, GestureAction.Notifications,
            GestureAction.Flashlight, GestureAction.Lock, GestureAction.OpenApp("p/a.b:c"),
        ).forEach { assertEquals(it, GestureAction.decode(it.encode(), GestureAction.None)) }
    }

    @Test fun unknownOrMissingTextGivesTheDefault() {
        assertEquals(GestureAction.Search, GestureAction.decode(null, GestureAction.Search))
        assertEquals(GestureAction.Search, GestureAction.decode("from-the-future", GestureAction.Search))
    }

    @Test fun sideSwipesOnlyActPastTheOuterPages() {
        assertEquals(Gesture.SWIPE_RIGHT, gestureFor(Swipe.RIGHT, page = 0, pageCount = 3))
        assertEquals(Gesture.SWIPE_LEFT, gestureFor(Swipe.LEFT, page = 2, pageCount = 3))
        assertNull(gestureFor(Swipe.RIGHT, page = 1, pageCount = 3))
        assertNull(gestureFor(Swipe.LEFT, page = 0, pageCount = 3))
    }

    @Test fun downIsAGestureAndUpIsNotConfigurable() {
        assertEquals(Gesture.SWIPE_DOWN, gestureFor(Swipe.DOWN, 1, 3))
        assertNull(gestureFor(Swipe.UP, 0, 1))
    }
}
