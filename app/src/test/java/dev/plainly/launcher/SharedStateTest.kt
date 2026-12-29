package dev.plainly.launcher

import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Android can run two copies of the activity (one opened as an app, one as home). */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class SharedStateTest {
    @Test fun bothCopiesShareOneLayout() {
        val first = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        val second = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        assertSame(first.state, second.state)
        second.state.update(second.state.layout.add("a"))
        assertEquals(listOf(listOf("a")), first.state.layout.pages)
    }
}
