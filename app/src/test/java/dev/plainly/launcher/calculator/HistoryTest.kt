package dev.plainly.launcher.calculator

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class HistoryTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()

    @Test fun newestFirstAndOnlyFiftyKept() {
        repeat(60) { History.add(context, "$it+0", it.toDouble()) }
        val entries = History.load(context)
        assertEquals(50, entries.size)
        assertEquals("59+0", entries.first().expression)
    }

    @Test fun theSameSumTwiceIsKeptOnce() {
        History.add(context, "1+1", 2.0); History.add(context, "1+1", 2.0)
        assertEquals(1, History.load(context).size)
    }

    @Test fun clearing() {
        History.add(context, "1+1", 2.0); History.clear(context)
        assertEquals(0, History.load(context).size)
    }
}
