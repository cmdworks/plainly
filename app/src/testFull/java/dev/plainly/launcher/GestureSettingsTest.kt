package dev.plainly.launcher

import android.accessibilityservice.AccessibilityService
import android.content.Context
import android.content.Intent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import dev.plainly.launcher.gesture.Gesture
import dev.plainly.launcher.gesture.GestureAction
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** Choosing gestures in settings, and what they then do on home. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w390dp-h844dp-xhdpi")
class GestureSettingsTest {
    @get:Rule val compose = createEmptyComposeRule()

    private val app = ApplicationProvider.getApplicationContext<PlainlyApp>()

    @Before fun welcomed() {
        app.getSharedPreferences("settings", Context.MODE_PRIVATE).edit().putBoolean("welcomed", true).commit()
    }

    private fun open(category: String) = ActivityScenario.launch<MainActivity>(
        Intent(app, MainActivity::class.java).setAction(Intent.ACTION_MAIN).addCategory(category),
    )

    private fun swipeDown() = compose.onRoot().performTouchInput {
        swipe(center, center + Offset(0f, 500f), 200)
    }

    @Test fun swipeDownSearchesUntilChanged() {
        open(Intent.CATEGORY_HOME).use {
            swipeDown()
            compose.onNodeWithText("Search apps").assertIsDisplayed()
        }
    }

    @Test fun aChosenActionIsSavedAndUsed() {
        open(Intent.CATEGORY_LAUNCHER).use {
            compose.onNodeWithText("Gestures").performScrollTo().performClick()
            compose.onNodeWithText("Swipe down").performClick()
            compose.onNodeWithText("Nothing").performClick()
            compose.waitForIdle()
            assertEquals(GestureAction.None, app.state.action(Gesture.SWIPE_DOWN))
        }
        open(Intent.CATEGORY_HOME).use {
            swipeDown()
            compose.onNodeWithText("Search apps").assertDoesNotExist()
        }
    }

    @Test fun choosingLockWithoutPermissionExplainsIt() {
        open(Intent.CATEGORY_LAUNCHER).use {
            compose.onNodeWithText("Gestures").performScrollTo().performClick()
            compose.onNodeWithText("Double tap").performClick()
            compose.onNodeWithText("Lock screen").performClick()
            compose.onNodeWithText("One permission needed").assertIsDisplayed()
        }
    }

    private fun doubleTap() = compose.onRoot().performTouchInput { doubleClick(center) }

    @Test fun doubleTapExplainsThePermissionUntilItIsAllowed() {
        open(Intent.CATEGORY_HOME).use {
            doubleTap()
            compose.onNodeWithText("One permission needed").assertIsDisplayed()
            compose.onNodeWithText("No, don't use this gesture").performClick()
            doubleTap()
            compose.onNodeWithText("One permission needed").assertDoesNotExist()
            assertEquals(GestureAction.None, app.state.action(Gesture.DOUBLE_TAP))
        }
    }

    @Test fun doubleTapLocksTheScreenOnceAllowed() {
        val service = Robolectric.buildService(GestureService::class.java).create().get()
        GestureService::class.java.getDeclaredMethod("onServiceConnected").apply { isAccessible = true }.invoke(service)
        open(Intent.CATEGORY_HOME).use {
            doubleTap()
            compose.waitForIdle()
            assertEquals(listOf(AccessibilityService.GLOBAL_ACTION_LOCK_SCREEN), shadowOf(service).globalActionsPerformed)
        }
        service.onDestroy()
    }

    /** Google Play asks for a clear yes or no before sending someone to the accessibility switch. */
    @Test fun thePermissionScreenAsksForAgreement() {
        open(Intent.CATEGORY_HOME).use {
            doubleTap()
            compose.onNodeWithText("Agree and open settings").assertIsDisplayed()
            compose.onNodeWithText("No, don't use this gesture").assertIsDisplayed()
            compose.onNodeWithText("collects no data", substring = true).assertIsDisplayed()
        }
    }
}
