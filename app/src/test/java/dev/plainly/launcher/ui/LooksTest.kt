package dev.plainly.launcher.ui

import androidx.compose.ui.test.onAllNodesWithTag
import org.junit.Assert.assertEquals
import dev.plainly.launcher.layout.homeLook
import dev.plainly.launcher.layout.Person
import dev.plainly.launcher.layout.IconSize
import dev.plainly.launcher.layout.HomeLook
import android.graphics.Bitmap
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import androidx.test.core.app.ApplicationProvider
import dev.plainly.launcher.BuiltIn
import dev.plainly.launcher.apps.AppEntry
import dev.plainly.launcher.layout.HomeLayout
import dev.plainly.launcher.layout.Widget
import dev.plainly.launcher.layout.WidgetKind
import dev.plainly.launcher.notes.Note
import dev.plainly.launcher.widgets.AlarmWidget
import dev.plainly.launcher.widgets.BatteryWidget
import dev.plainly.launcher.widgets.ClockWidget
import dev.plainly.launcher.widgets.NoteWidget
import androidx.compose.foundation.layout.size
import androidx.compose.ui.unit.dp
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** Pictures of the launcher's own screens, and that nothing falls off small or large-text phones. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w390dp-h844dp-xhdpi")
class LooksTest {
    @get:Rule val compose = createComposeRule()

    private val context = ApplicationProvider.getApplicationContext<android.app.Application>()
    private val own = BuiltIn.entries.map { AppEntry(context.packageName, it.key(context).substringAfter('/'), it.label) }
    private val others = listOf("Camera", "Maps", "Messages", "Music", "Phone", "Weather").map { AppEntry("p.$it", "Main", it) }
    private val apps = (own + others).sortedBy { it.label }

    private fun show(mode: ThemeMode, content: @Composable () -> Unit) = compose.setContent {
        PlainlyTheme(mode) { Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background, content = content) }
    }

    private fun shot(name: String) {
        compose.waitForIdle()
        File("build/screens").mkdirs()
        File("build/screens/$name.png").outputStream().use {
            compose.onRoot().captureToImage().asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, it)
        }
    }

    private val keys = own.map { it.key } + others[1].key
    private val plain = HomeLayout(pages = listOf(keys, listOf(others[5].key)), dock = others.take(4).map { it.key })
    private val withWidgets = plain.copy(
        pages = listOf(listOf("widget:1", "widget:2") + keys.take(4)),
        widgets = mapOf("widget:1" to Widget(WidgetKind.CLOCK), "widget:2" to Widget(WidgetKind.BATTERY)),
    )

    private fun home(mode: ThemeMode, layout: HomeLayout = plain, wallpaper: Color? = null) = show(mode) {
        HomeScreen(
            layout, apps.associateBy { it.key }, remember { AppIcons(context) }, "Sunday 27 December", "10:24",
            onLaunch = { _, _ -> }, onLayout = {}, onAppInfo = {}, onUninstall = {}, onOpenDrawer = {}, onGesture = {}, onOpenSettings = {},
            onWallpaper = wallpaper, day = 0.433f, note = "Weekend trip, 3 left",
            widget = { _, item -> if (item.kind == WidgetKind.CLOCK) ClockWidget("10:24", "Sun 27 Dec") else BatteryWidget(72, false) },
        )
    }

    private fun everythingFits() = listOf("10:24", "Weekend trip, 3 left", "Search or do a sum", "Files", "Maps").forEach {
        compose.onNodeWithText(it).assertIsDisplayed()
    }

    @Test fun homeInLight() { home(ThemeMode.LIGHT); everythingFits(); shot("home-light") }
    @Test fun homeAtNight() { home(ThemeMode.DARK); shot("home-dark") }
    @Test fun homeWithWidgets() { home(ThemeMode.LIGHT, withWidgets); shot("home-widgets") }

    private fun homeYourWay(look: HomeLook, name: String, layout: HomeLayout) {
        homeLook = look
        try { home(ThemeMode.LIGHT, layout.addPerson(Person("Asha Singh", "123 4567"))); shot(name) } finally { homeLook = HomeLook() }
    }

    @Test fun fiveLargeIconsInOneColour() = homeYourWay(HomeLook(IconSize.LARGE, 5, oneColour = true), "home-five", withWidgets)
    @Test fun smallIconsWithoutNames() = homeYourWay(HomeLook(IconSize.SMALL, 5, names = false), "home-no-names", plain)

    @Test fun someoneOnHomeCanBeCalled() {
        val asked = mutableListOf<Pair<String, Boolean>>()
        show(ThemeMode.LIGHT) {
            HomeScreen(
                HomeLayout().addPerson(Person("Asha Singh", "123 4567")), emptyMap(), remember { AppIcons(context) }, "", "10:24",
                onLaunch = { _, _ -> }, onLayout = {}, onAppInfo = {}, onUninstall = {}, onOpenDrawer = {}, onGesture = {}, onOpenSettings = {},
                onPerson = { who, call -> asked += who.number to call },
            )
        }
        listOf("Call", "Message").forEach {
            compose.onNodeWithContentDescription("Asha Singh").performClick()
            compose.onNodeWithText(it).performClick()
        }
        assertEquals(listOf("123 4567" to true, "123 4567" to false), asked)
    }

    @Test @Config(qualifiers = "w320dp-h640dp-xhdpi")
    fun homeOnASmallPhone() { home(ThemeMode.LIGHT); compose.onNodeWithText("Files").assertIsDisplayed(); shot("home-small") }

    @Test @Config(qualifiers = "w390dp-h844dp-xhdpi", fontScale = 1.5f)
    fun homeWithLargeText() { home(ThemeMode.LIGHT); everythingFits(); shot("home-large-text") }

    @Test fun theRestStepsBackWhileAMenuIsOpen() {
        home(ThemeMode.LIGHT)
        compose.onNodeWithContentDescription("Notes").performTouchInput { longClick() }
        compose.onNodeWithText("Remove from home").assertIsDisplayed()
        compose.waitForIdle()
        File("build/screens/home-held.png").outputStream().use {
            compose.onAllNodes(isRoot())[0].captureToImage().asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, it)
        }
    }

    private fun drawer(mode: ThemeMode) = show(mode) {
        DrawerScreen(apps, remember { AppIcons(context) }, focusSearch = false, onLaunch = {}, onAddToHome = {}, onAppInfo = {}, onUninstall = {})
    }

    @Test fun allAppsInLight() { drawer(ThemeMode.LIGHT); shot("drawer-light") }
    @Test fun allAppsAtNight() { drawer(ThemeMode.DARK); shot("drawer-dark") }

    @Test fun settingsAtNight() {
        show(ThemeMode.DARK) {
            SettingsScreen(
                ThemeMode.DARK, {}, {}, {}, BuiltIn.entries.map { it to (it.ordinal % 2 == 0) }, { _, _ -> }, {}, false, {}, {}, {}, {}, {}, true, {},
            )
        }
        shot("settings-dark")
    }

    @Test fun homeWithANoteAndTheNextAlarm() {
        show(ThemeMode.LIGHT) {
            androidx.compose.foundation.layout.Row(Modifier.fillMaxSize()) {
                androidx.compose.foundation.layout.Box(Modifier.size(180.dp, 184.dp)) { NoteWidget(Note(1, "Weekend trip\n○ Jacket\n◉ Passport", 1)) {} }
                androidx.compose.foundation.layout.Box(Modifier.size(180.dp, 184.dp)) { AlarmWidget("7:30", "In 8 h 20 min") {} }
            }
        }
        compose.onNodeWithText("Weekend trip", useUnmergedTree = true).assertIsDisplayed()
        compose.onNodeWithText("7:30", useUnmergedTree = true).assertIsDisplayed()
        shot("widgets-new")
    }

    private fun settings() = show(ThemeMode.LIGHT) {
        SettingsScreen(ThemeMode.LIGHT, {}, {}, {}, BuiltIn.entries.map { it to true }, { _, _ -> }, {}, false, {}, {}, {}, {}, {}, true, {})
    }

    @Test @Config(qualifiers = "hi-rIN-w390dp-h844dp-xhdpi") fun homeInHindi() { home(ThemeMode.LIGHT); compose.onNodeWithText("खोजें या हिसाब करें").assertIsDisplayed(); shot("home-hindi") }
    @Test @Config(qualifiers = "hi-rIN-w390dp-h844dp-xhdpi") fun settingsInHindi() { settings(); shot("settings-hindi") }
    @Test @Config(qualifiers = "w390dp-h844dp-xhdpi", fontScale = 2f) fun settingsWithTheLargestText() { settings(); shot("settings-largest-text") }
    @Test @Config(qualifiers = "w390dp-h844dp-xhdpi", fontScale = 2f) fun homeWithTheLargestText() { home(ThemeMode.LIGHT); everythingFits(); shot("home-largest-text") }
    @Test @Config(qualifiers = "w800dp-h1280dp-hdpi") fun homeOnATablet() { home(ThemeMode.LIGHT, withWidgets); shot("tablet-home") }
    @Test @Config(qualifiers = "w800dp-h1280dp-hdpi") fun settingsOnATablet() { settings(); shot("tablet-settings") }

    @Test @Config(qualifiers = "w1280dp-h800dp-hdpi")
    fun turningATabletDoesNotMoveIconsForGood() {
        val kept = mutableListOf<HomeLayout>()
        val many = HomeLayout(pages = listOf((1..32).map { "p.$it/Main" }))
        val named = (1..32).map { AppEntry("p.$it", "Main", "App $it") }.associateBy { it.key }
        show(ThemeMode.LIGHT) {
            HomeScreen(
                many, named, remember { AppIcons(context) }, "Sunday 27 December", "10:24", onLaunch = { _, _ -> }, onLayout = { kept += it },
                onAppInfo = {}, onUninstall = {}, onOpenDrawer = {}, onGesture = {}, onOpenSettings = {},
            )
        }
        compose.onNodeWithText("App 1").assertIsDisplayed()
        check(compose.onAllNodesWithTag("dot").fetchSemanticsNodes().size > 1)
        assertEquals(emptyList<HomeLayout>(), kept)
        shot("tablet-sideways")
    }

    @Test fun anAlarmRings() {
        show(ThemeMode.DARK) { dev.plainly.launcher.clock.RingScreen(listOf(dev.plainly.launcher.clock.Alarm(1, 7, 30, label = "Work")), {}) {} }
        compose.onNodeWithText("Snooze 10 min").assertIsDisplayed()
        compose.onNodeWithText("Stop").assertIsDisplayed()
        shot("ring")
    }
}
