package dev.plainly.launcher.scanner

import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import dev.plainly.launcher.gallery.render
import dev.plainly.launcher.ui.PlainlyTheme
import dev.plainly.launcher.ui.ThemeMode
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.ByteArrayOutputStream

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w390dp-h844dp-xhdpi")
class PaperTest {
    @get:Rule val compose = createComposeRule()

    @Test fun slantedPaperComesOutStraight() {
        val corners = listOf(Offset(0.2f, 0.1f), Offset(0.8f, 0.2f), Offset(0.9f, 0.9f), Offset(0.1f, 0.8f))
        val table = Bitmap.createBitmap(200, 200, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.BLUE) }
        val paper = Path().apply {
            corners.forEachIndexed { i, at -> if (i == 0) moveTo(at.x * 200, at.y * 200) else lineTo(at.x * 200, at.y * 200) }
            close()
        }
        Canvas(table).drawPath(paper, Paint().apply { color = Color.WHITE })
        val flat = straighten(table, corners)
        listOf(3 to 3, flat.width - 4 to 3, flat.width - 4 to flat.height - 4, 3 to flat.height - 4, flat.width / 2 to flat.height / 2)
            .forEach { (x, y) -> assertEquals("$x,$y", Color.WHITE, flat.getPixel(x, y)) }
    }

    @Test fun cornersKeepToTheirOwnQuarter() {
        val moved = moveCorner(moveCorner(wholePaper, 0, Offset(2f, 2f)), 2, Offset(-2f, 2f))
        assertEquals(listOf(Offset(0.45f, 0.45f), wholePaper[1], Offset(0.55f, 1f), wholePaper[3]), moved)
    }

    @Test fun greyPaperTurnsWhiteAndInkStaysDark() {
        val sheet = Bitmap.createBitmap(2, 1, Bitmap.Config.ARGB_8888).apply { setPixel(0, 0, Color.rgb(190, 185, 175)); setPixel(1, 0, Color.rgb(50, 50, 70)) }
        val done = render(sheet, blackAndWhite)
        assertTrue(Color.red(done.getPixel(0, 0)) > 240)
        assertTrue(Color.red(done.getPixel(1, 0)) < 60)
    }

    @Test fun thePdfSaysWhereEverythingIs() {
        val out = ByteArrayOutputStream()
        writePdf(out, listOf(PdfPage(ByteArray(300) { it.toByte() }, 1000, 1414), PdfPage(ByteArray(50), 1414, 1000)))
        val text = out.toString("ISO-8859-1")
        assertTrue(text.startsWith("%PDF-1.4\n") && text.endsWith("%%EOF\n"))
        val table = text.substringAfterLast("startxref\n").substringBefore("\n").toInt()
        assertTrue(text.startsWith("xref\n0 9\n", table))
        val places = text.substring(table).lines().drop(3).take(8).map { it.take(10).toInt() }
        places.forEachIndexed { i, at -> assertTrue("object ${i + 1}", text.startsWith("${i + 1} 0 obj\n", at)) }
        assertTrue("/MediaBox [0 0 595 841]" in text && "/MediaBox [0 0 842 595]" in text)
    }

    private fun read(code: Bitmap): String? {
        val light = ByteArray(code.width * code.height) { (code.getPixel(it % code.width, it / code.width) and 0xFF).toByte() }
        return CodeReader().read(light, code.width, code.height, code.width)
    }

    @Test fun ourOwnScannerReadsWhatWeMake() {
        listOf("https://example.com/a?b=1", "नमस्ते दुनिया").forEach { assertEquals(it, read(makeCode(it)!!)) }
        assertEquals(Scanned.Wifi("My;Net:\"5\"", "p\\w,d"), scanned(read(makeCode(wifiCode("My;Net:\"5\"", "p\\w,d"))!!)!!))
        assertEquals(Scanned.Wifi("Open", null), scanned(wifiCode("Open", "")))
        assertNull(makeCode("x".repeat(5000)))
    }

    @Test fun aCodeAppearsAsItIsTyped() {
        val shared = mutableListOf<Bitmap>()
        compose.setContent { PlainlyTheme(ThemeMode.LIGHT) { MakeCodePage({ shared += it }, {}) {} } }
        compose.onNodeWithContentDescription("Share").assertIsNotEnabled()
        compose.onNodeWithText("Wi-Fi").performClick()
        compose.onAllNodes(hasSetTextAction())[0].performTextInput("Home")
        compose.onNodeWithContentDescription("The code").assertExists()
        compose.onNodeWithContentDescription("Share").performClick()
        compose.runOnIdle { assertEquals("WIFI:T:nopass;S:Home;;", read(shared.single())) }
    }
}
