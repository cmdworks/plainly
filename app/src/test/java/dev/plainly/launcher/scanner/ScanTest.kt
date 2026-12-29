package dev.plainly.launcher.scanner

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import com.google.zxing.BarcodeFormat
import com.google.zxing.MultiFormatWriter
import dev.plainly.launcher.ui.PlainlyTheme
import dev.plainly.launcher.ui.ThemeMode
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w390dp-h844dp-xhdpi")
class ScanTest {
    @get:Rule val compose = createComposeRule()

    /** A camera picture of a code: brightness only, with unused bytes at the end of each row. */
    private fun picture(text: String, format: BarcodeFormat, turned: Boolean = false): Pair<ByteArray, Triple<Int, Int, Int>> {
        val m = MultiFormatWriter().encode(text, format, 320, 240)
        val w = if (turned) m.height else m.width
        val h = if (turned) m.width else m.height
        val stride = w + 16
        val data = ByteArray(stride * h)
        for (y in 0 until h) for (x in 0 until w) {
            val dark = if (turned) m.get(y, m.height - 1 - x) else m.get(x, y)
            data[y * stride + x] = if (dark) 20 else -26
        }
        return data to Triple(w, h, stride)
    }

    private fun read(text: String, format: BarcodeFormat, turned: Boolean = false) =
        picture(text, format, turned).let { (data, size) -> CodeReader().read(data, size.first, size.second, size.third) }

    @Test fun readsCodes() {
        assertEquals("https://example.com/a", read("https://example.com/a", BarcodeFormat.QR_CODE))
        assertEquals("5901234123457", read("5901234123457", BarcodeFormat.EAN_13))
        assertEquals("sideways", "5901234123457", read("5901234123457", BarcodeFormat.EAN_13, turned = true))
        assertEquals(null, CodeReader().read(ByteArray(100 * 100), 100, 100, 100))
    }

    @Test fun tellsWhatACodeIs() {
        assertEquals(Scanned.Link("https://a.example/x"), scanned("https://a.example/x"))
        assertEquals(Scanned.Link("HTTP://A.EXAMPLE"), scanned("HTTP://A.EXAMPLE"))
        assertEquals(Scanned.Text("javascript:alert(1)"), scanned("javascript:alert(1)"))
        assertEquals(Scanned.Text("intent://x#Intent;end"), scanned("intent://x#Intent;end"))
        assertEquals(Scanned.Wifi("My;Net", "p:w"), scanned("WIFI:T:WPA;S:My\\;Net;P:p\\:w;;"))
        assertEquals(Scanned.Wifi("Open", null), scanned("WIFI:S:Open;T:nopass;;"))
    }

    @Test fun aLinkIsOnlyOpenedWhenTapped() {
        val opened = mutableListOf<String>()
        compose.setContent {
            PlainlyTheme(ThemeMode.LIGHT) { ScanResult("https://example.com/long", { opened += it }, {}, {}) {} }
        }
        compose.onNodeWithText("https://example.com/long").assertIsDisplayed()
        compose.runOnIdle { assertEquals(emptyList<String>(), opened) }
        compose.onNodeWithText("Open link").performClick()
        compose.runOnIdle { assertEquals(listOf("https://example.com/long"), opened) }
    }
}
