package dev.plainly.launcher

import android.content.Context
import android.content.Intent
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import dev.plainly.launcher.layout.WidgetKind
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w390dp-h844dp-xhdpi")
class WidgetPickTest {
    @get:Rule val compose = createEmptyComposeRule()

    private val app = ApplicationProvider.getApplicationContext<PlainlyApp>()

    @Before fun welcomed() {
        app.getSharedPreferences("settings", Context.MODE_PRIVATE).edit().putBoolean("welcomed", true).commit()
    }

    @Test fun addingAClockPutsItOnHome() {
        ActivityScenario.launch<MainActivity>(
            Intent(app, MainActivity::class.java).setAction(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER),
        ).use {
            compose.onNodeWithText("Add widget").performScrollTo().performClick()
            compose.onNodeWithText("Clock").performClick()
            compose.onNodeWithContentDescription("Clock widget").assertIsDisplayed()
            assertEquals(WidgetKind.CLOCK, app.state.layout.widgets.values.single().kind)
        }
    }
}
