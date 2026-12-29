package dev.plainly.launcher.gallery

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import dev.plainly.launcher.ui.PlainlyTheme
import dev.plainly.launcher.ui.ThemeMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@org.robolectric.annotation.GraphicsMode(org.robolectric.annotation.GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w390dp-h844dp-xhdpi")
class CleanUpTest {
    @get:Rule val compose = createComposeRule()

    private fun item(id: Long, size: Long, taken: Long = id, favourite: Boolean = false, trashed: Boolean = false, video: Boolean = false) =
        MediaItem(id, taken, "Camera", video, favourite, trashed, size)

    @Test fun onlyFilesThatAreReallyTheSameAreCopies() {
        val items = listOf(item(1, 100, taken = 9), item(2, 100, taken = 3), item(3, 100), item(4, 70), item(5, 100, trashed = true), item(6, 0), item(7, 0))
        val read = mutableListOf<Long>()
        val found = duplicates(items) { read += it.id; if (it.id == 3L) "other" else "same" }
        // The oldest is first, to keep.
        assertEquals(listOf(listOf(2L, 1L)), found.map { same -> same.map { it.id } })
        assertEquals("files with a size of their own are never read", listOf(1L, 2L, 3L), read)
    }

    @Test fun aFavouriteIsTheOneToKeep() {
        val found = duplicates(listOf(item(1, 5), item(2, 5, favourite = true))) { "same" }
        assertEquals(listOf(2L, 1L), found.single().map { it.id })
    }

    @Test fun aFileThatCannotBeReadIsNeverACopy() = assertTrue(duplicates(listOf(item(1, 5), item(2, 5))) { null }.isEmpty())

    @Test fun selectingExtrasLeavesOneOfEach() {
        val deleted = mutableListOf<Long>()
        val items = listOf(item(1, 5_000_000), item(2, 5_000_000), item(3, 5_000_000), item(4, 9_000_000))
        compose.setContent { PlainlyTheme(ThemeMode.LIGHT) { CleanUp(items, { deleted += it.map(MediaItem::id) }, { "same" }) {} } }
        compose.waitUntil(5000) { compose.onAllNodesWithText("Select extras").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("Select extras").performClick()
        compose.onNodeWithText("2 selected · 10 MB").assertIsDisplayed()
        compose.onNodeWithText("Delete").performClick()
        compose.runOnIdle { assertEquals(listOf(2L, 3L), deleted) }
    }

    @Test fun aSlideshowPlaysPhotosOnly() {
        val shown = listOf(item(1, 1), item(2, 1), item(3, 1, video = true), item(4, 1))
        assertEquals(listOf(2L, 4L), toPlay(shown, listOf(shown[1])).map { it.id })
        assertEquals(listOf(1L, 4L), toPlay(shown, listOf(shown[0], shown[3])).map { it.id })
        assertEquals(emptyList<Long>(), toPlay(shown.take(3), listOf(shown[2])).map { it.id })
    }

    @Test fun aSlideshowGoesOnByItselfSkipsWhatCannotBeShownAndEnds() {
        var open by mutableStateOf(true)
        val asked = mutableListOf<Long>()
        compose.mainClock.autoAdvance = false
        compose.setContent {
            if (open) Slideshow(listOf(item(1, 1), item(2, 1), item(3, 1)), { asked += it.id; if (it.id == 2L) null else ImageBitmap(4, 4) }) { open = false }
        }
        compose.mainClock.advanceTimeBy(1000)
        assertEquals(listOf(1L), asked)
        compose.mainClock.advanceTimeBy(4000)
        assertEquals(listOf(1L, 2L, 3L), asked)
        assertTrue(open)
        compose.mainClock.advanceTimeBy(5000)
        assertFalse(open)
    }
}
