package dev.plainly.launcher

import android.content.Context
import android.content.Intent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import dev.plainly.launcher.ui.darkTextOn
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w390dp-h844dp-xhdpi")
class LookAndFeelTest {
    @get:Rule val compose = createEmptyComposeRule()

    private val app = ApplicationProvider.getApplicationContext<PlainlyApp>()

    @Before fun welcomed() {
        app.getSharedPreferences("settings", Context.MODE_PRIVATE).edit().putBoolean("welcomed", true).commit()
    }

    private fun open(category: String) = ActivityScenario.launch<MainActivity>(
        Intent(app, MainActivity::class.java).setAction(Intent.ACTION_MAIN).addCategory(category),
    )

    @Test fun theDrawerShowsWhileBeingPulledAndOpensOnRelease() {
        open(Intent.CATEGORY_HOME).use {
            compose.onNodeWithText("Search apps").assertDoesNotExist()
            compose.onRoot().performTouchInput { down(center); moveBy(Offset(0f, -300f)); moveBy(Offset(0f, -100f)) }
            compose.onNodeWithText("Search apps").assertExists()
            compose.onRoot().performTouchInput { up() }
            compose.onNodeWithText("Search apps").assertIsDisplayed()
        }
    }

    /** The plain sky and ground is the look; the wallpaper is a choice. */
    @Test fun wallpaperIsOffUntilSwitchedOn() {
        assertFalse(app.state.wallpaper)
        open(Intent.CATEGORY_LAUNCHER).use {
            compose.onNodeWithText("Show wallpaper").performClick()
            compose.waitForIdle()
            assertTrue(app.state.wallpaper)
        }
    }

    @Test fun theSearchBarOnHomeOpensSearch() {
        open(Intent.CATEGORY_HOME).use {
            compose.onNodeWithText("Search or do a sum").performClick()
            compose.onNodeWithText("Search apps").assertIsFocused()
        }
    }

    @Test fun backFromAScreenInsideSettingsReturnsToSettings() {
        open(Intent.CATEGORY_LAUNCHER).use {
            compose.onNodeWithText("Gestures").performScrollTo().performClick()
            compose.onNodeWithContentDescription("Back").performClick()
            compose.onNodeWithText("Built-in apps").assertExists()
        }
    }

    @Test fun textColourFollowsTheWallpaper() {
        assertTrue(darkTextOn(0xFFF5F0E6.toInt()))
        assertFalse(darkTextOn(0xFF102040.toInt()))
    }
}
