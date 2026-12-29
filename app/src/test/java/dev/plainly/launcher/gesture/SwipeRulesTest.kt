package dev.plainly.launcher.gesture

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SwipeRulesTest {
    private fun swipe(x: Float, y: Float, dx: Float, dy: Float) =
        classifySwipe(x, y, dx, dy, width = 1000f, height = 2000f, edge = 60f, bottomInset = 100f, minDistance = 120f)

    @Test fun upAndDown() {
        assertEquals(Swipe.UP, swipe(500f, 1500f, 0f, -300f))
        assertEquals(Swipe.DOWN, swipe(500f, 500f, 10f, 300f))
    }

    @Test fun largerAxisWins() {
        assertEquals(Swipe.LEFT, swipe(500f, 900f, -300f, 200f))
        assertEquals(Swipe.RIGHT, swipe(500f, 900f, 300f, -200f))
    }

    @Test fun sideEdgesBelongToAndroid() {
        assertNull(swipe(20f, 900f, 400f, 0f))
        assertNull(swipe(980f, 900f, -400f, 0f))
    }

    @Test fun bottomInsetBelongsToAndroid() = assertNull(swipe(500f, 1950f, 0f, -600f))

    @Test fun shortMoveIsNotASwipe() = assertNull(swipe(500f, 900f, 0f, -80f))
}
