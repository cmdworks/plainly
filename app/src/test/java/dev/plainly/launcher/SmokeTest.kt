package dev.plainly.launcher

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** Starts the real activity and walks its screens in a simulated Android. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w390dp-h844dp-xhdpi")
class SmokeTest {
    @get:Rule val compose = createEmptyComposeRule()

    private fun shot(name: String) {
        val dir = File("build/screens").apply { mkdirs() }
        File(dir, "$name.png").outputStream().use {
            compose.onRoot().captureToImage().asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, it)
        }
    }

    private fun prefs() = ApplicationProvider.getApplicationContext<Context>()
        .getSharedPreferences("settings", Context.MODE_PRIVATE)

    @Test fun firstOpenShowsWelcomeThenHomeDrawerWork() {
        ActivityScenario.launch(MainActivity::class.java).use {
            compose.onNodeWithText("A calmer home screen").assertIsDisplayed()
            shot("welcome")
            compose.onNodeWithText("Not now").performClick()
            compose.waitForIdle()
            shot("home")
            compose.onNodeWithContentDescription("Open app drawer", useUnmergedTree = true)
            compose.onNode(hasClickAction()).performClick()
            compose.onNodeWithText("Search apps").assertIsDisplayed()
            shot("drawer")
        }
    }

    private fun home() = Intent(ApplicationProvider.getApplicationContext<Context>(), MainActivity::class.java)
        .setAction(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)

    @Test fun swipeUpOpensDrawer() {
        prefs().edit().putBoolean("welcomed", true).commit()
        ActivityScenario.launch<MainActivity>(home()).use {
            compose.onRoot().performTouchInput {
                swipe(androidx.compose.ui.geometry.Offset(centerX, height * 0.7f), androidx.compose.ui.geometry.Offset(centerX, height * 0.3f))
            }
            compose.onNodeWithText("Search apps").assertIsDisplayed()
        }
    }

    @Test fun longPressOnEmptySpaceOpensSettings() {
        prefs().edit().putBoolean("welcomed", true).commit()
        ActivityScenario.launch<MainActivity>(home()).use {
            compose.onRoot().performTouchInput { longClick(center) }
            compose.onNodeWithText("Set as default home app").performScrollTo().assertIsDisplayed()
            shot("settings")
        }
    }
}
