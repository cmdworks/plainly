package dev.plainly.launcher.recorder

import android.graphics.Bitmap
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import dev.plainly.launcher.ui.PlainlyTheme
import dev.plainly.launcher.ui.ThemeMode
import org.junit.Assert.assertEquals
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
class RecorderScreenTest {
    @get:Rule val compose = createComposeRule()

    private val done = mutableListOf<String>()
    private var now by mutableStateOf<Now?>(null)
    private val clips = listOf(Clip(1, "Monday meeting", 1_798_000_000_000, 723_000, 5_400_000), Clip(2, "Idea", 1_797_000_000_000, 7_400, 60_000))

    private fun show() = compose.setContent {
        PlainlyTheme(ThemeMode.LIGHT) {
            Surface(color = MaterialTheme.colorScheme.background) {
                RecorderScreen(
                    clips, now, playing = null,
                    RecorderActions(
                        record = { done += "record" }, pause = { done += "pause" }, stop = { done += "stop" },
                        play = { done += "play ${it.id}" }, share = { done += "share ${it.id}" },
                        rename = { clip, name -> done += "rename ${clip.id} $name" }, delete = { done += "delete ${it.id}" },
                    ),
                )
            }
        }
    }

    @Test fun recordThenStop() {
        show()
        compose.onNodeWithContentDescription("Record").performClick()
        now = Now(61_000, paused = false, level = 0.5f)
        compose.onNodeWithText("1:01").assertIsDisplayed()
        compose.onNodeWithContentDescription("Pause").performClick()
        now = Now(61_000, paused = true, level = 0f)
        compose.onNodeWithContentDescription("Resume").assertIsDisplayed()
        compose.onNodeWithContentDescription("Stop").performClick()
        compose.runOnIdle { assertEquals(listOf("record", "pause", "stop"), done) }
    }

    @Test fun renameAndDelete() {
        show()
        compose.waitForIdle()
        File("build/screens").mkdirs()
        File("build/screens/recorder.png").outputStream().use {
            compose.onRoot().captureToImage().asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, it)
        }
        compose.onNodeWithText("Idea").performClick()
        compose.onAllNodesWithContentDescription("More")[1].performClick()
        compose.onNodeWithText("Rename").performClick()
        compose.onNode(hasSetTextAction()).performTextReplacement("Big idea")
        compose.onNodeWithText("Save").performClick()
        compose.onAllNodesWithContentDescription("More")[0].performClick()
        compose.onNodeWithText("Delete").performClick()
        compose.runOnIdle { assertEquals(listOf("play 2", "rename 2 Big idea"), done) }
        compose.onNodeWithText("Delete").performClick()
        compose.runOnIdle { assertEquals("delete 1", done.last()) }
    }

    @Test fun theWaveGrowsWhileRecording() {
        show()
        repeat(40) { i ->
            now = Now(i * 100L, paused = false, level = (i * 7 % 10) / 10f)
            compose.waitForIdle()
        }
        compose.onNodeWithText("0:03").assertIsDisplayed()
        File("build/screens").mkdirs()
        File("build/screens/recorder-on.png").outputStream().use {
            compose.onRoot().captureToImage().asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, it)
        }
    }
}
