package dev.plainly.launcher.ui

import androidx.compose.ui.test.*
import androidx.compose.ui.unit.dp
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.core.app.ApplicationProvider
import dev.plainly.launcher.apps.AppEntry
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w390dp-h844dp-xhdpi")
class DrawerPullTest {
    @get:Rule val compose = createComposeRule()

    private val pulled = mutableListOf<Float>()
    private var released = 0

    private fun show() = compose.setContent {
        PlainlyTheme(ThemeMode.LIGHT) {
            DrawerScreen(
                apps = List(40) { AppEntry("p.$it", "Main", "App %02d".format(it)) },
                icons = AppIcons(ApplicationProvider.getApplicationContext()), focusSearch = false,
                onLaunch = {}, onAddToHome = {}, onAppInfo = {}, onUninstall = {},
                onPull = { pulled += it }, onPullEnd = { released++ },
            )
        }
    }

    @Test fun pullingDownAtTheTopMovesTheDrawer() {
        show()
        compose.onNodeWithText("App 01").performTouchInput { swipeDown(endY = centerY + 600f) }
        compose.runOnIdle { assert(pulled.sum() > 100f) { "$pulled" }; assertEquals(1, released) }
    }

    @Test fun scrollingTheListDoesNot() {
        show()
        compose.onNodeWithText("App 05").performTouchInput { swipeUp(endY = centerY - 600f) }
        compose.runOnIdle { assertEquals(emptyList<Float>(), pulled) }
    }

    @Test fun theSearchBoxAnswersSumsAndOffersCallAndWeb() {
        val called = mutableListOf<String>()
        val web = mutableListOf<String>()
        compose.setContent {
            PlainlyTheme(ThemeMode.LIGHT) {
                DrawerScreen(
                    apps = emptyList(), icons = AppIcons(ApplicationProvider.getApplicationContext()),
                    focusSearch = false, onLaunch = {}, onAddToHome = {}, onAppInfo = {}, onUninstall = {},
                    onCall = { called += it }, onWebSearch = { web += it },
                    shortcuts = { emptyList() },
                )
            }
        }
        compose.onNodeWithText("Search apps").performTextInput("6*7")
        compose.onNodeWithText("= 42").assertIsDisplayed()
        compose.onNodeWithText("6*7").performTextReplacement("98765 43210")
        compose.onNodeWithText("Call 98765 43210").performClick()
        compose.onNodeWithText("Search the web").performClick()
        compose.runOnIdle { assertEquals(listOf("9876543210"), called); assertEquals(listOf("98765 43210"), web) }
    }

    @Test fun theLetterStripIsWideEnoughToHit() {
        show()
        compose.onNodeWithTag("letters").assertWidthIsAtLeast(48.dp)
    }
}
