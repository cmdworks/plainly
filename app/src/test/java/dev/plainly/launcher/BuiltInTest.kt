package dev.plainly.launcher

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import dev.plainly.launcher.apps.AppEntry
import org.junit.Assert.assertEquals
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
class BuiltInTest {
    @get:Rule val compose = createEmptyComposeRule()

    private val app = ApplicationProvider.getApplicationContext<PlainlyApp>()

    @Before fun welcomed() {
        app.getSharedPreferences("settings", Context.MODE_PRIVATE).edit().putBoolean("welcomed", true).commit()
    }

    private fun state(activity: String) =
        app.packageManager.getComponentEnabledSetting(ComponentName(app, "dev.plainly.launcher.$activity"))

    @Test fun bothStartOff() {
        BuiltIn.entries.forEach { assertFalse(it.isOn(app)) }
    }

    @Test fun theSettingsSwitchAddsAndRemovesTheApp() {
        ActivityScenario.launch<MainActivity>(
            Intent(app, MainActivity::class.java).setAction(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER),
        ).use {
            compose.onNodeWithText("Calculator").performClick()
            compose.waitForIdle()
            assertTrue(BuiltIn.CALCULATOR.isOn(app))
            assertEquals(PackageManager.COMPONENT_ENABLED_STATE_ENABLED, state("calculator.CalculatorActivity"))
            compose.onNodeWithText("Calculator").performClick()
            compose.waitForIdle()
            assertFalse(BuiltIn.CALCULATOR.isOn(app))
        }
    }

    /** Uninstalling a built-in app would remove Plainly itself. */
    @Test fun builtInsCannotBeUninstalled() {
        assertFalse(canUninstall(AppEntry("dev.plainly.launcher", "dev.plainly.launcher.gallery.GalleryActivity", "Gallery")))
        assertTrue(canUninstall(AppEntry("dev.plainly.launcher", "dev.plainly.launcher.MainActivity", "Plainly")))
        assertTrue(canUninstall(AppEntry("other.app", "other.app.Main", "Other")))
    }

    /** The MIT licence has to travel with the app. */
    @Test fun licencesCanBeRead() {
        ActivityScenario.launch<MainActivity>(
            Intent(app, MainActivity::class.java).setAction(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER),
        ).use {
            compose.onNodeWithText("Open-source licences").performScrollTo().performClick()
            compose.onNodeWithText("Ziracode", substring = true).assertExists()
        }
    }
}
