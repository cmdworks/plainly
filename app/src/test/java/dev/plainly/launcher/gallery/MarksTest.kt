package dev.plainly.launcher.gallery

import android.graphics.Bitmap
import android.graphics.Color
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import dev.plainly.launcher.ui.PlainlyTheme
import dev.plainly.launcher.ui.ThemeMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w390dp-h844dp-xhdpi")
class MarksTest {
    @get:Rule val compose = createComposeRule()
    private val sheet = Bitmap.createBitmap(200, 100, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.WHITE) }

    @Test fun whatIsHiddenIsGoneUpToTheEdge() {
        val done = render(sheet, Edits(marks = listOf(Hidden(Offset(0.5f, 0.6f), Offset(0.2f, 0.3f)))))
        for (x in 40 until 100) for (y in 30 until 60) assertEquals(Color.BLACK, done.getPixel(x, y))
        assertEquals(Color.WHITE, done.getPixel(38, 45))
        assertEquals(Color.WHITE, done.getPixel(70, 62))
    }

    /** A thin line has soft edges. */
    private fun assertRed(done: Bitmap, x: Int, y: Int) =
        assertTrue(done.getPixel(x, y).let { Color.red(it) == 255 && Color.green(it) < 128 })

    @Test fun marksStayInPlaceWhenThePictureIsCutAndTurned() {
        val line = Drawn(listOf(Offset(0.1f, 0.5f), Offset(0.4f, 0.5f)), Color.RED)
        assertRed(render(sheet, Edits(marks = listOf(line))), 50, 50)
        assertRed(render(sheet, Edits(marks = listOf(line), crop = Rect(0.2f, 0.4f, 1f, 1f))), 10, 10)
        val turned = Edits(marks = listOf(line)).turned()
        assertRed(render(sheet, turned), 50, 50)
        assertEquals(Edits(marks = listOf(line)).marks.single().let { (it as Drawn).points.first().x }, (turned.onlyMarks().marks.single() as Drawn).points.first().x, 0.001f)
        assertEquals(0, turned.onlyMarks().turns)
    }

    @Test fun drawWriteHideAndUndo() {
        var saved: Edits? = null
        compose.setContent { PlainlyTheme(ThemeMode.LIGHT) { PhotoEditor(sheet.asImageBitmap(), busy = false, onSave = { saved = it }) {} } }
        val photo = compose.onNodeWithContentDescription("Photo to crop")
        compose.onNodeWithText("Hide").performClick()
        photo.performTouchInput { swipe(center, center + Offset(60f, 40f)) }
        compose.onNodeWithText("Draw").performClick()
        compose.onNodeWithContentDescription("Blue").performClick()
        photo.performTouchInput { swipe(center, center + Offset(-60f, 40f)) }
        compose.onNodeWithText("Write").performClick()
        photo.performTouchInput { click(center) }
        compose.onNode(hasSetTextAction()).performTextInput("Hello")
        compose.onNodeWithText("Add").performClick()
        compose.onNodeWithContentDescription("Save a copy").performClick()
        compose.runOnIdle { assertEquals(listOf(Hidden::class, Drawn::class, Written::class), saved!!.marks.map { it::class }) }
        compose.onNodeWithContentDescription("Undo").performClick()
        compose.onNodeWithContentDescription("Save a copy").performClick()
        compose.runOnIdle {
            assertEquals(2, saved!!.marks.size)
            assertTrue((saved!!.marks[1] as Drawn).points.size > 2)
        }
    }

    @Test fun aCutKeepsAtLeastASecond() {
        assertEquals(4000f..5000f, moveCut(0f..5000f, start = true, to = 4900f, length = 9000f))
        assertEquals(2000f..3000f, moveCut(2000f..5000f, start = false, to = 100f, length = 9000f))
        assertEquals(2000f..9000f, moveCut(2000f..5000f, start = false, to = 99000f, length = 9000f))
        assertEquals(0f..600f, moveCut(0f..600f, start = false, to = 100f, length = 600f))
    }
}
