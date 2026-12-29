package dev.plainly.launcher.gallery

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.semantics.SemanticsActions
import androidx.test.core.app.ApplicationProvider
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import dev.plainly.launcher.ui.PlainlyTheme
import dev.plainly.launcher.ui.ThemeMode
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import java.time.LocalDate
import java.time.ZoneId

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w390dp-h844dp-xhdpi")
class GalleryScreenTest {
    @get:Rule val compose = createComposeRule()

    private val now = LocalDate.now().atTime(12, 0).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
    private val items = listOf(
        MediaItem(1, now, "Camera", video = false),
        MediaItem(2, now - 1000, "Screenshots", video = true),
    )
    private var asked = 0
    private val shared = mutableListOf<Long>()
    private val deleted = mutableListOf<Long>()
    private val played = mutableListOf<Long>()
    private val favoured = mutableListOf<Pair<Long, Boolean>>()
    private val restored = mutableListOf<Long>()
    private val gone = mutableListOf<Long>()

    private fun show(access: Access, media: List<MediaItem>? = items) = compose.setContent {
        PlainlyTheme(ThemeMode.LIGHT) {
            GalleryScreen(
                access = access, items = media, onAsk = { asked++ },
                actions = GalleryActions(
                    share = { shared += it.map(MediaItem::id) }, trash = { deleted += it.map(MediaItem::id) },
                    favourite = { items, on -> favoured += items.map { it.id to on } },
                    restore = { restored += it.map(MediaItem::id) }, deleteForever = { gone += it.map(MediaItem::id) },
                    openElsewhere = { played += it.id },
                ),
            )
        }
    }

    private fun save(name: String) {
        File("build/screens").mkdirs()
        File("build/screens/$name.png").outputStream().use {
            compose.onRoot().captureToImage().asAndroidBitmap().compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it)
        }
    }

    @Test fun withoutAccessItSaysWhyAndAsks() {
        show(Access.NONE)
        compose.onNodeWithText("Allow access").performClick()
        compose.runOnIdle { assertEquals(1, asked) }
    }

    @Test fun partialAccessIsSaidAndCanBeChanged() {
        show(Access.PARTIAL)
        compose.onNodeWithText("Only some photos are shown.", substring = true).assertIsDisplayed()
        compose.onNodeWithText("Change").performClick()
        compose.runOnIdle { assertEquals(1, asked) }
    }

    @Test fun noPhotos() {
        show(Access.FULL, emptyList())
        compose.onNodeWithText("No photos yet").assertIsDisplayed()
    }

    @Test fun gridThenAlbums() {
        show(Access.FULL)
        compose.onNodeWithText("Today").assertIsDisplayed()
        save("gallery")
        compose.onNodeWithText("Albums").performClick()
        compose.onNodeWithText("Screenshots").performClick()
        compose.onAllNodes(hasContentDescription("Video")).assertCountEquals(1)
    }

    @Test fun openShareAndDelete() {
        show(Access.FULL)
        compose.onNodeWithContentDescription("Photo").performClick()
        compose.onNodeWithContentDescription("Share").performClick()
        compose.onNodeWithContentDescription("Delete").performClick()
        compose.runOnIdle { assertEquals(listOf(1L), shared); assertEquals(listOf(1L), deleted) }
    }

    @Test fun selectingSeveral() {
        show(Access.FULL)
        compose.onNodeWithContentDescription("Photo").performTouchInput { longClick() }
        compose.onNodeWithContentDescription("Video").performClick()
        compose.onNodeWithText("2 selected").assertIsDisplayed()
        save("gallery-select")
        compose.onNodeWithContentDescription("Favourite").performClick()
        compose.runOnIdle { assertEquals(listOf(1L to true, 2L to true), favoured) }
        // Done with that choice: a tap opens again.
        compose.onNodeWithText("2 selected").assertDoesNotExist()
        compose.onNodeWithContentDescription("Photo").performTouchInput { longClick() }
        compose.onNodeWithContentDescription("Delete").performClick()
        compose.runOnIdle { assertEquals(listOf(1L), deleted) }
    }

    @Test fun untickingTheLastOneEndsSelecting() {
        show(Access.FULL)
        compose.onNodeWithContentDescription("Photo").performTouchInput { longClick() }
        compose.onNodeWithContentDescription("Photo").performClick()
        compose.onNodeWithText("selected", substring = true).assertDoesNotExist()
        compose.onNodeWithText("Gallery").assertIsDisplayed()
    }

    @Test fun favouritesAndRecentlyDeleted() {
        show(Access.FULL, items + MediaItem(3, now, "Camera", false, favourite = true) + MediaItem(4, now, "Camera", false, trashed = true))
        compose.onAllNodesWithContentDescription("Photo").assertCountEquals(2)
        compose.onNodeWithText("Albums").performClick()
        compose.onNodeWithText("Favourites").assertIsDisplayed()
        compose.onNodeWithText("Recently deleted").performClick()
        compose.onNodeWithContentDescription("Photo").performClick()
        compose.onNodeWithContentDescription("Share").assertDoesNotExist()
        compose.onNodeWithText("Restore").performClick()
        compose.onNodeWithText("Delete forever").performClick()
        compose.runOnIdle { assertEquals(listOf(4L), restored); assertEquals(listOf(4L), gone) }
    }

    @Test fun aVideoOpensInTheApp() {
        show(Access.FULL)
        compose.onNodeWithContentDescription("Video").performClick()
        compose.onNodeWithContentDescription("Play").performClick()
        compose.onNodeWithContentDescription("Position").assertExists()
        compose.runOnIdle { assertEquals(emptyList<Long>(), played) }
    }

    @Test fun deletingFromTheViewerShowsTheNextPhoto() {
        var media by androidx.compose.runtime.mutableStateOf(
            listOf(MediaItem(1, now, "Camera", false), MediaItem(2, now - 1, "Camera", true), MediaItem(3, now - 2, "Camera", false)),
        )
        compose.setContent {
            PlainlyTheme(ThemeMode.LIGHT) {
                GalleryScreen(Access.FULL, media, onAsk = {},
                    actions = GalleryActions(trash = { gone -> media = media - gone.toSet() }))
            }
        }
        compose.onAllNodesWithContentDescription("Photo").onFirst().performClick()
        compose.onNodeWithContentDescription("Delete").performClick()
        compose.onNodeWithContentDescription("Play").assertIsDisplayed()
    }

    private fun pinchIn() = compose.onRoot().performTouchInput {
        pinch(center - Offset(300f, 0f), center - Offset(50f, 0f), center + Offset(300f, 0f), center + Offset(50f, 0f))
    }

    private val thisMonth = LocalDate.now().let { monthLabel(it.withDayOfMonth(1), it) }

    private fun savedSize() = ApplicationProvider.getApplicationContext<android.app.Application>()
        .getSharedPreferences("gallery", 0).getInt("size", NORMAL_SIZE)

    @Test fun pinchingChangesTheSizeAndItIsRemembered() {
        show(Access.FULL)
        compose.onNodeWithText("Today").assertIsDisplayed()
        pinchIn()
        compose.onNodeWithText(thisMonth).assertIsDisplayed()
        compose.onNodeWithText("Today").assertDoesNotExist()
        compose.runOnIdle { assertEquals(3, savedSize()) }
    }

    @Test fun screenReadersCanChangeTheSize() {
        show(Access.FULL)
        fun act(label: String) {
            val actions = compose.onNodeWithContentDescription("Photo").fetchSemanticsNode().config[SemanticsActions.CustomActions]
            compose.runOnIdle { actions.first { it.label == label }.action() }
        }
        act("Smaller pictures"); act("Smaller pictures")
        compose.onNodeWithText(thisMonth).assertIsDisplayed()
        act("Larger pictures")
        compose.onNodeWithText("Today").assertIsDisplayed()
    }

    private val three = items + MediaItem(3, now - 2000, "Camera", video = false)

    @Test fun holdThenSlideSelectsAllBetween() {
        show(Access.FULL, three)
        val tiles = compose.onAllNodes(hasContentDescription("Photo") or hasContentDescription("Video"))
        val from = tiles[0].fetchSemanticsNode().boundsInRoot.center
        val to = tiles[2].fetchSemanticsNode().boundsInRoot.center
        compose.onRoot().performTouchInput {
            down(from)
            advanceEventTime(1000)
            moveTo(to)
            up()
        }
        compose.onNodeWithText("3 selected").assertIsDisplayed()
    }

    @Test fun selectAllOfADay() {
        show(Access.FULL)
        compose.onNodeWithText("Select all").assertDoesNotExist()
        compose.onNodeWithContentDescription("Photo").performTouchInput { longClick() }
        compose.onNodeWithText("Select all").performClick()
        compose.onNodeWithText("2 selected").assertIsDisplayed()
    }

    @Test fun theSizeOfWhatIsSelected() {
        var media by androidx.compose.runtime.mutableStateOf(
            listOf(MediaItem(1, now, "Camera", false, size = 40_000_000), MediaItem(2, now - 1, "Camera", true, size = 46_000_000)),
        )
        compose.setContent { PlainlyTheme(ThemeMode.LIGHT) { GalleryScreen(Access.FULL, media, onAsk = {}, actions = GalleryActions()) } }
        compose.onNodeWithContentDescription("Photo").performTouchInput { longClick() }
        compose.onNodeWithContentDescription("Video").performClick()
        compose.onNodeWithText("2 selected · 86 MB").assertIsDisplayed()
        // Deleted by another app meanwhile.
        media = media.take(1)
        compose.onNodeWithText("1 selected · 40 MB").assertIsDisplayed()
    }

    private val moved = mutableListOf<Pair<List<Long>, String>>()
    private val copied = mutableListOf<Pair<List<Long>, String>>()

    private fun showFolders() {
        compose.setContent {
            PlainlyTheme(ThemeMode.LIGHT) {
                GalleryScreen(
                    Access.FULL,
                    listOf(
                        MediaItem(1, now, "Camera", false, folder = "DCIM/Camera/"),
                        MediaItem(2, now - 1, "Screenshots", true, folder = "Pictures/Screenshots/"),
                    ),
                    onAsk = {},
                    actions = GalleryActions(
                        move = { items, folder -> moved += items.map { it.id } to folder },
                        copy = { items, folder -> copied += items.map { it.id } to folder },
                    ),
                )
            }
        }
        compose.onNodeWithContentDescription("Photo").performTouchInput { longClick() }
        compose.onNodeWithContentDescription("More").performClick()
    }

    @Test fun moveFromMore() {
        showFolders()
        compose.onNodeWithText("Move to album").performClick()
        compose.onNodeWithText("Screenshots").performClick()
        compose.runOnIdle { assertEquals(listOf(listOf(1L) to "Pictures/Screenshots/"), moved) }
        compose.onNodeWithText("Gallery").assertIsDisplayed()
    }

    @Test fun aNewAlbumNeedsAPlainName() {
        showFolders()
        compose.onNodeWithText("Copy to album").performClick()
        compose.onNodeWithText("Copies may not keep the place a photo was taken.").assertIsDisplayed()
        compose.onNodeWithText("New album").performClick()
        compose.onNodeWithText("Save").assertIsNotEnabled()
        listOf("a/b", "..", " ", ".trip").forEach {
            compose.onNode(hasSetTextAction()).performTextReplacement(it)
            compose.onNodeWithText("Save").assertIsNotEnabled()
        }
        compose.onNode(hasSetTextAction()).performTextReplacement("Trip")
        compose.onNodeWithText("Save").performClick()
        compose.runOnIdle { assertEquals(listOf(listOf(1L) to "Pictures/Trip/"), copied) }
    }

    private fun showChanging(media: () -> List<MediaItem>) = compose.setContent {
        PlainlyTheme(ThemeMode.LIGHT) {
            GalleryScreen(Access.FULL, media(), onAsk = {}, actions = GalleryActions(share = { shared += it.map(MediaItem::id) }))
        }
    }

    @Test fun aPhotoThatArrivedMeanwhileCanBeHeld() {
        var media by androidx.compose.runtime.mutableStateOf(listOf(MediaItem(1, now - 10, "Camera", false)))
        showChanging { media }
        compose.waitForIdle()
        media = listOf(MediaItem(2, now, "Camera", true)) + media
        compose.onNodeWithContentDescription("Video").performTouchInput { longClick() }
        compose.onNodeWithContentDescription("Share").performClick()
        compose.runOnIdle { assertEquals(listOf(2L), shared) }
    }

    @Test fun whenAllThatWasSelectedIsGoneATapOpensAgain() {
        var media by androidx.compose.runtime.mutableStateOf(items)
        showChanging { media }
        compose.onNodeWithContentDescription("Video").performTouchInput { longClick() }
        compose.onNodeWithContentDescription("More").performClick()
        compose.onNodeWithText("Move to album").performClick()
        media = items.take(1)
        compose.onNodeWithText("Gallery").assertIsDisplayed()
        compose.onNodeWithContentDescription("Photo").performClick()
        compose.onNodeWithContentDescription("Info").assertIsDisplayed()
        compose.onNodeWithContentDescription("Back").performClick()
        // The album page must not come back by itself.
        compose.onNodeWithContentDescription("Photo").performTouchInput { longClick() }
        compose.onNodeWithText("1 selected").assertIsDisplayed()
    }

    @Test fun afterScrollingTheHeldPictureIsTheOneSelected() {
        val many = (1L..200L).map { MediaItem(it, now - it, "Camera", video = it % 40 == 0L) }
        showChanging { many }
        // Down, further down and back, so tiles are used again for other pictures.
        for (index in listOf(60, 150, 30, 117)) compose.onNode(hasScrollToIndexAction()).performScrollToIndex(index)
        compose.onAllNodesWithContentDescription("Video").onFirst().performTouchInput { longClick() }
        compose.onNodeWithContentDescription("Share").performClick()
        compose.runOnIdle { assertEquals(listOf(120L), shared) }
    }
}
