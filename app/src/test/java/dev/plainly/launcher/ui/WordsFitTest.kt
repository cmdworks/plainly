package dev.plainly.launcher.ui

import android.graphics.Bitmap
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import dev.plainly.launcher.habits.Habit
import dev.plainly.launcher.habits.HabitsScreen
import dev.plainly.launcher.recorder.Clip
import dev.plainly.launcher.recorder.RecorderActions
import dev.plainly.launcher.recorder.RecorderScreen
import dev.plainly.launcher.scanner.MakeCodePage
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.time.LocalDate

/** Hindi and the largest text on a phone: pictures to look at, and that what is pressed is still there. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "hi-rIN-w360dp-h740dp-xhdpi", fontScale = 1.5f)
class WordsFitTest {
    @get:Rule val compose = createComposeRule()

    private fun show(name: String, content: @Composable () -> Unit) {
        compose.setContent { PlainlyTheme(ThemeMode.LIGHT) { Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background, content = content) } }
        compose.waitForIdle()
        File("build/screens").mkdirs()
        File("build/screens/$name.png").outputStream().use { compose.onRoot().captureToImage().asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, it) }
        assertTrue(compose.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading)).fetchSemanticsNodes().isNotEmpty())
    }

    @Test fun habits() {
        val today = LocalDate.of(2026, 12, 31)
        show("fit-habits") { HabitsScreen(listOf(Habit(1, "पानी पीना", setOf(today.toEpochDay(), today.toEpochDay() - 1))), today) {} }
        compose.onNodeWithContentDescription("नई आदत").assertIsDisplayed()
    }

    @Test fun makeACode() {
        show("fit-code") { MakeCodePage({}, {}) {} }
        compose.onAllNodesWithText("टेक्स्ट या लिंक", useUnmergedTree = true)[0].assertIsDisplayed()
        compose.onNodeWithContentDescription("शेयर करें").assertIsDisplayed()
    }

    @Test fun recorder() {
        show("fit-recorder") { RecorderScreen(listOf(Clip(1, "Idea", 60_000, 1_000_000, 1)), null, null, RecorderActions()) }
        compose.onNodeWithContentDescription("रिकॉर्ड करें").assertIsDisplayed()
    }
}
