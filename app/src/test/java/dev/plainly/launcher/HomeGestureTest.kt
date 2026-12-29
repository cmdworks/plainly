package dev.plainly.launcher

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.foundation.layout.Box
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import dev.plainly.launcher.layout.Widget
import dev.plainly.launcher.layout.WidgetKind
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.core.app.ApplicationProvider
import dev.plainly.launcher.apps.AppEntry
import dev.plainly.launcher.gesture.Gesture
import dev.plainly.launcher.layout.HomeLayout
import dev.plainly.launcher.ui.*
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** Touch behaviour of the home screen, with sample apps. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w390dp-h844dp-xhdpi")
class HomeGestureTest {
    @get:Rule val compose = createComposeRule()

    private val apps = listOf("Alpha", "Bravo", "Delta", "Echo").map { AppEntry("p.$it", "Main", it) }
    private val launched = mutableListOf<String>()
    private var drawer = 0
    private val gestures = mutableListOf<Gesture>()
    private var settings = 0
    private var showClock = true
    private val pulls = mutableListOf<Float>()
    private val bounds = mutableListOf<androidx.compose.ui.geometry.Rect?>()
    private var buzzes = 0
    private val haptics = object : HapticFeedback {
        override fun performHapticFeedback(hapticFeedbackType: HapticFeedbackType) { buzzes++ }
    }
    private var layout by mutableStateOf(
        HomeLayout(pages = listOf(listOf(apps[0].key, apps[1].key, apps[2].key)), dock = listOf(apps[3].key)),
    )

    private fun show() = compose.setContent {
        val icons = remember { AppIcons(ApplicationProvider.getApplicationContext()) }
        PlainlyTheme(ThemeMode.LIGHT) {
            CompositionLocalProvider(LocalHapticFeedback provides haptics) { Surface(Modifier.fillMaxSize()) { HomeScreen(
                layout = layout, apps = apps.associateBy { it.key }, icons = icons,
                date = "Friday, 25 December", time = "9:41",
                onLaunch = { app, from -> launched += app.label; bounds += from }, onDrawerDrag = { pulls += it }, clock = showClock, widget = { _, _ -> Box(Modifier.fillMaxSize().semantics { contentDescription = "a widget" }) }, shortcuts = { listOf(MenuAction("New ${it.label}") { launched += "shortcut" }) }, onLayout = { layout = it },
                onAppInfo = {}, onUninstall = {},
                onOpenDrawer = { drawer++ }, onGesture = { gestures += it }, onOpenSettings = { settings++ },
            ) } }
        }
    }

    private fun centre(label: String) =
        compose.onNodeWithContentDescription(label).fetchSemanticsNode().boundsInRoot.center

    /** In the same cell but clear of the icon: reorders instead of making a folder. */
    private fun beside(label: String) = centre(label) - Offset(75f, 0f)

    private fun drag(from: Offset, to: Offset) = compose.onRoot().performTouchInput {
        down(from)
        advanceEventTime(800)
        moveTo(from)
        for (step in 1..10) moveTo(from + (to - from) * (step / 10f))
        up()
    }

    private fun keys(vararg index: Int) = index.map { apps[it].key }

    @Test fun tapLaunches() {
        show()
        compose.onNodeWithContentDescription("Bravo").performTouchInput { click() }
        compose.runOnIdle { assertEquals(listOf("Bravo"), launched) }
    }

    @Test fun longPressOnAnIconShowsItsMenuWithoutLaunching() {
        show()
        compose.onNodeWithContentDescription("Alpha").performTouchInput { longClick() }
        compose.onNodeWithText("Remove from home").assertIsDisplayed()
        compose.runOnIdle { assertEquals(emptyList<String>(), launched); assertEquals(0, settings) }
    }

    @Test fun longPressOnEmptySpaceOpensSettings() {
        show()
        compose.onRoot().performTouchInput { longClick(center) }
        compose.runOnIdle { assertEquals(1, settings) }
    }

    @Test fun draggingReordersIcons() {
        show()
        compose.waitForIdle()
        drag(centre("Delta"), beside("Alpha"))
        compose.runOnIdle { assertEquals(listOf(keys(2, 0, 1)), layout.pages) }
    }

    @Test fun draggingASecondTimeUsesTheNewPositions() {
        show()
        compose.waitForIdle()
        drag(centre("Delta"), beside("Alpha"))
        compose.waitForIdle()
        drag(centre("Bravo"), beside("Delta"))
        compose.runOnIdle { assertEquals(listOf(keys(1, 2, 0)), layout.pages) }
    }

    @Test fun draggingToTheDockMovesTheApp() {
        show()
        compose.waitForIdle()
        val dock = centre("Echo")
        drag(centre("Alpha"), Offset(dock.x + 200f, dock.y))
        compose.runOnIdle {
            assertEquals(keys(3, 0), layout.dock)
            assertEquals(listOf(keys(1, 2)), layout.pages)
        }
    }

    @Test fun swipeUpStartingOnAnIconOpensTheDrawerAndLaunchesNothing() {
        show()
        val from = compose.run { waitForIdle(); centre("Alpha") }
        compose.onRoot().performTouchInput { swipe(from + Offset(0f, 400f), from, 200) }
        compose.onRoot().performTouchInput { swipe(from, from - Offset(0f, 250f), 200) }
        compose.runOnIdle { assertEquals(2, drawer); assertEquals(emptyList<String>(), launched) }
    }

    @Test fun swipeDownIsReported() {
        show()
        compose.onRoot().performTouchInput { swipe(center, center + Offset(0f, 400f), 200) }
        compose.runOnIdle { assertEquals(listOf(Gesture.SWIPE_DOWN), gestures) }
    }

    @Test fun screenshotWithApps() {
        show()
        File("build/screens").mkdirs()
        File("build/screens/home-apps.png").outputStream().use {
            compose.onRoot().captureToImage().asAndroidBitmap()
                .compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it)
        }
    }

    @Test fun theDraggedIconStaysIconSized() {
        show()
        compose.waitForIdle()
        val from = centre("Alpha")
        compose.onRoot().performTouchInput { down(from); advanceEventTime(800); moveTo(from + Offset(0f, 300f)) }
        compose.onNodeWithTag("dragged", useUnmergedTree = true).assertWidthIsEqualTo(64.dp).assertHeightIsEqualTo(64.dp)
        compose.onRoot().performTouchInput { up() }
    }

    @Test fun aSlowSwipeOnEmptySpaceStillOpensTheDrawer() {
        show()
        compose.onRoot().performTouchInput { swipe(center, center - Offset(0f, 500f), 1500) }
        compose.runOnIdle { assertEquals(1, drawer); assertEquals(0, settings) }
    }

    @Test fun aSlowSwipeFromAnIconDoesNotMoveIt() {
        show()
        compose.waitForIdle()
        val before = layout
        val from = centre("Alpha")
        compose.onRoot().performTouchInput { swipe(from, from + Offset(0f, 600f), 1500) }
        compose.runOnIdle { assertEquals(before, layout); assertEquals(listOf(Gesture.SWIPE_DOWN), gestures) }
    }

    @Test fun aShortFlickOverAnIconDoesNotLaunchIt() {
        show()
        compose.onNodeWithContentDescription("Alpha").performTouchInput {
            swipe(center, center + Offset(0f, 60f), 100)
        }
        compose.runOnIdle { assertEquals(emptyList<String>(), launched) }
    }

    @Test fun aGestureTakenOverByAndroidDoesNothing() {
        show()
        compose.onRoot().performTouchInput { down(center); moveBy(Offset(0f, -500f)); cancel() }
        compose.runOnIdle { assertEquals(0, drawer) }
    }

    @Test fun twoFingersAreNotASwipe() {
        show()
        compose.onRoot().performTouchInput {
            down(0, center); down(1, center + Offset(150f, 0f))
            moveBy(0, Offset(0f, -500f)); moveBy(1, Offset(0f, -500f)); up(0); up(1)
        }
        compose.runOnIdle { assertEquals(0, drawer) }
    }

    @Test fun moreAppsThanFitAreSpreadOverPages() {
        layout = HomeLayout(pages = listOf(List(30) { "p.x$it/Main" }))
        show()
        compose.runOnIdle {
            assertEquals(30, layout.pages.flatten().size)
            assert(layout.pages.size > 1 && layout.pages.all { it.size <= 24 && it.size % 4 == 0 || it == layout.pages.last() })
        }
    }

    private fun sideSwipe(dx: Float) = compose.onRoot().performTouchInput {
        swipe(center - Offset(dx / 2, 0f), center + Offset(dx / 2, 0f), 200)
    }

    @Test fun sideSwipesAreReportedOnASinglePage() {
        show()
        sideSwipe(400f)
        sideSwipe(-400f)
        compose.runOnIdle { assertEquals(listOf(Gesture.SWIPE_RIGHT, Gesture.SWIPE_LEFT), gestures) }
    }

    @Test fun swipingBetweenPagesTurnsThePageAndNothingElse() {
        layout = HomeLayout(pages = listOf(listOf(apps[0].key), listOf(apps[1].key)))
        show()
        sideSwipe(-600f)
        compose.onNodeWithContentDescription("Bravo").assertIsDisplayed()
        sideSwipe(600f)
        compose.onNodeWithContentDescription("Alpha").assertIsDisplayed()
        compose.runOnIdle { assertEquals(emptyList<Gesture>(), gestures) }
    }

    @Test fun doubleTapOnEmptySpaceIsReported() {
        show()
        compose.onRoot().performTouchInput { doubleClick(center) }
        compose.runOnIdle { assertEquals(listOf(Gesture.DOUBLE_TAP), gestures) }
    }

    @Test fun oneTapOrTwoSlowTapsAreNotADoubleTap() {
        show()
        compose.onRoot().performTouchInput { click(center); advanceEventTime(1000); click(center) }
        compose.runOnIdle { assertEquals(emptyList<Gesture>(), gestures) }
    }

    @Test fun doubleTappingAnIconIsNotAHomeDoubleTap() {
        show()
        compose.onNodeWithContentDescription("Alpha").performTouchInput { doubleClick() }
        compose.runOnIdle { assertEquals(emptyList<Gesture>(), gestures) }
    }

    @Test fun theDrawerFollowsAnUpwardFinger() {
        show()
        compose.onRoot().performTouchInput { down(center); moveBy(Offset(0f, -200f)); moveBy(Offset(0f, -200f)) }
        compose.runOnIdle { assert(pulls.last() > 0.2f && pulls.last() < 0.3f) { "$pulls" } }
        compose.onRoot().performTouchInput { up() }
        compose.runOnIdle { assertEquals(1, drawer) }
    }

    @Test fun aDrawerPullThatIsTakenBackIsCancelled() {
        show()
        compose.onRoot().performTouchInput { down(center); moveBy(Offset(0f, -200f)); moveBy(Offset(0f, 190f)); up() }
        compose.runOnIdle { assertEquals(0f, pulls.last()); assertEquals(0, drawer) }
    }

    @Test fun sidewaysSwipesDoNotPullTheDrawer() {
        show()
        sideSwipe(400f)
        compose.runOnIdle { assert(pulls.all { it == 0f }) { "$pulls" } }
    }

    @Test fun launchingSaysWhereTheIconIsSoTheAppCanGrowFromIt() {
        show()
        compose.onNodeWithContentDescription("Bravo").performTouchInput { click() }
        compose.runOnIdle { assert(bounds.single()!!.width > 0) }
    }

    @Test fun pickingUpAnIconBuzzesOnce() {
        show()
        compose.onNodeWithContentDescription("Alpha").performTouchInput { longClick() }
        compose.runOnIdle { assertEquals(1, buzzes) }
    }

    @Test fun pageDotsOnlyWithMoreThanOnePage() {
        show()
        compose.onAllNodesWithTag("dot").assertCountEquals(0)
        layout = HomeLayout(pages = listOf(listOf(apps[0].key), listOf(apps[1].key)))
        compose.onAllNodesWithTag("dot").assertCountEquals(2)
    }

    @Test fun holdingAtTheRightEdgeStartsANewPage() {
        show()
        compose.waitForIdle()
        val from = centre("Alpha")
        compose.onRoot().performTouchInput { down(from); advanceEventTime(800); moveTo(Offset(width - 10f, from.y)) }
        // Let the screen notice the finger is at the edge, then hold it there.
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(1500)
        compose.waitForIdle()
        compose.onRoot().performTouchInput { moveTo(Offset(width / 2f, from.y)); up() }
        compose.runOnIdle { assertEquals(listOf(keys(1, 2), keys(0)), layout.pages) }
    }

    @Test fun droppingOnAnIconMakesAFolderThatOpens() {
        show()
        compose.waitForIdle()
        drag(centre("Delta"), centre("Alpha"))
        compose.waitForIdle()
        assertEquals(listOf("p.Alpha/Main", "p.Delta/Main"), layout.folders.values.single().apps)
        compose.onNodeWithContentDescription("Folder").performTouchInput { click() }
        compose.onNodeWithContentDescription("Delta").performTouchInput { click() }
        compose.runOnIdle { assertEquals(listOf("Delta"), launched) }
    }

    @Test fun holdingAnAppShowsItsOwnShortcuts() {
        show()
        compose.onNodeWithContentDescription("Alpha").performTouchInput { longClick() }
        compose.onNodeWithText("New Alpha").performClick()
        compose.runOnIdle { assertEquals(listOf("shortcut"), launched) }
    }

    @Test fun aWidgetTakesRoomAndCanBeRemovedByHoldingIt() {
        show()
        layout = HomeLayout(
            pages = listOf(listOf("widget:1", apps[0].key)), widgets = mapOf("widget:1" to Widget(WidgetKind.CLOCK, wide = true)),
        )
        compose.waitForIdle()
        val widget = centre("a widget")
        assert(centre("Alpha").y > widget.y) { "icons go under a wide widget" }
        compose.onNodeWithContentDescription("a widget").performTouchInput { longClick() }
        compose.onNodeWithText("Remove").performClick()
        compose.runOnIdle { assertEquals(listOf(listOf(apps[0].key)), layout.pages) }
    }

    @Test fun aSwipeOnAnotherAppsWidgetIsLeftToTheWidget() {
        show()
        layout = HomeLayout(pages = listOf(listOf("widget:1")), widgets = mapOf("widget:1" to Widget(WidgetKind.APP, wide = true, 1)))
        compose.waitForIdle()
        compose.onNodeWithContentDescription("a widget").performTouchInput { swipeUp() }
        compose.onNodeWithContentDescription("a widget").performTouchInput { swipeDown() }
        compose.runOnIdle { assertEquals(0, drawer); assertEquals(emptyList<Gesture>(), gestures); assert(pulls.all { it == 0f }) }
    }

    @Test fun screenReadersCanOpenTheHoldMenu() {
        show()
        compose.onNodeWithContentDescription("Alpha").performSemanticsAction(SemanticsActions.OnLongClick)
        compose.onNodeWithText("Remove from home").assertIsDisplayed()
    }

    @Test fun theLargeClockCanBeTurnedOff() {
        showClock = false
        show()
        compose.onNodeWithText("9:41").assertDoesNotExist()
    }
}
