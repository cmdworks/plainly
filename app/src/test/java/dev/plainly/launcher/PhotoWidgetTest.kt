package dev.plainly.launcher

import androidx.compose.material3.Surface
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.core.app.ApplicationProvider
import dev.plainly.launcher.layout.HomeLayout
import dev.plainly.launcher.layout.Widget
import dev.plainly.launcher.layout.WidgetKind
import dev.plainly.launcher.ui.*
import dev.plainly.launcher.widgets.PhotoWidget
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w390dp-h844dp-xhdpi")
class PhotoWidgetTest {
    @get:Rule val compose = createComposeRule()

    private var chosen = 0

    private fun show() = compose.setContent {
        PlainlyTheme(ThemeMode.LIGHT) {
            Surface {
                HomeScreen(
                    layout = HomeLayout(
                        pages = listOf(listOf("widget:1")), widgets = mapOf("widget:1" to Widget(WidgetKind.PHOTO)),
                    ),
                    apps = emptyMap(), icons = AppIcons(ApplicationProvider.getApplicationContext()),
                    date = "Monday", time = "9:00", onLaunch = { _, _ -> }, onLayout = {}, onAppInfo = {},
                    onUninstall = {}, onOpenDrawer = {}, onGesture = {}, onOpenSettings = {},
                    widget = { _, _ -> PhotoWidget(File("missing"), 0) { chosen++ } },
                )
            }
        }
    }

    @Test fun aTapChoosesAPhoto() {
        show()
        compose.onNodeWithContentDescription("Photo widget").performTouchInput { click() }
        compose.runOnIdle { assertEquals(1, chosen) }
    }

    @Test fun holdingOpensTheMenuInstead() {
        show()
        compose.onNodeWithContentDescription("Photo widget").performTouchInput { longClick() }
        compose.onNodeWithText("Remove").assertIsDisplayed()
        compose.runOnIdle { assertEquals(0, chosen) }
    }
}
