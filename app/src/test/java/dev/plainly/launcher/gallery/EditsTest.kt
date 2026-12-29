package dev.plainly.launcher.gallery

import android.graphics.Bitmap
import android.graphics.Color
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.asAndroidBitmap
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
import java.io.File

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w390dp-h844dp-xhdpi")
class EditsTest {
    @get:Rule val compose = createComposeRule()

    /** Red on the left, blue on the right. */
    private fun picture() = Bitmap.createBitmap(40, 20, Bitmap.Config.ARGB_8888).apply {
        for (x in 0 until 40) for (y in 0 until 20) setPixel(x, y, if (x < 20) Color.RED else Color.BLUE)
    }

    @Test fun turningGoesClockwise() {
        val turned = render(picture(), Edits(turns = 1))
        assertEquals(20 to 40, turned.width to turned.height)
        assertEquals(Color.RED, turned.getPixel(10, 5))
        assertEquals(Color.BLUE, turned.getPixel(10, 35))
    }

    @Test fun croppingKeepsTheChosenPart() {
        val right = render(picture(), Edits(crop = Rect(0.5f, 0f, 1f, 1f)))
        assertEquals(20 to 20, right.width to right.height)
        assertEquals(Color.BLUE, right.getPixel(0, 0))
    }

    @Test fun theCropTurnsWithThePicture() {
        val edits = Edits(crop = Rect(0.5f, 0f, 1f, 1f)).turned()
        assertEquals(Rect(0f, 0.5f, 1f, 1f), edits.crop)
        assertEquals(Color.BLUE, render(picture(), edits).getPixel(10, 10))
        var round = Edits(crop = Rect(0.25f, 0f, 1f, 0.5f))
        repeat(4) { round = round.turned() }
        assertEquals(Edits(crop = Rect(0.25f, 0f, 1f, 0.5f)), round)
    }

    @Test fun lightAndColour() {
        val grey = picture().apply { eraseColor(Color.rgb(100, 100, 100)) }
        assertTrue(Color.red(render(grey, Edits(light = 0.5f)).getPixel(0, 0)) > 100)
        assertTrue(Color.red(render(grey, Edits(light = -0.5f)).getPixel(0, 0)) < 100)
        val flat = render(picture(), Edits(colour = -1f)).getPixel(0, 0)
        assertEquals(Color.red(flat).toFloat(), Color.blue(flat).toFloat(), 2f)
    }

    @Test fun cornersMoveButKeepASize() {
        val full = Rect(0f, 0f, 1f, 1f)
        assertEquals(Rect(0.25f, 0.5f, 1f, 1f), moveCrop(full, CropHandle.TOP_LEFT, 0.25f, 0.5f))
        val small = moveCrop(full, CropHandle.TOP_LEFT, 2f, 2f)
        assertEquals(MIN_CROP, small.width, 0.001f)
        assertEquals(Rect(0f, 0f, 0.5f, 0.5f), moveCrop(Rect(0.25f, 0.25f, 0.75f, 0.75f), CropHandle.INSIDE, -1f, -1f))
    }

    @Test fun editorSavesWhatWasChosen() {
        var saved: Edits? = null
        compose.setContent {
            PlainlyTheme(ThemeMode.LIGHT) { PhotoEditor(picture().asImageBitmap(), busy = false, onSave = { saved = it }) {} }
        }
        compose.onNodeWithContentDescription("Save a copy").assertIsNotEnabled()
        compose.onNodeWithContentDescription("Rotate").performClick()
        compose.waitForIdle()
        File("build/screens").mkdirs()
        File("build/screens/gallery-edit.png").outputStream().use {
            compose.onRoot().captureToImage().asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, it)
        }
        compose.onNodeWithContentDescription("Save a copy").performClick()
        compose.runOnIdle { assertEquals(Edits(turns = 1), saved) }
    }
}
