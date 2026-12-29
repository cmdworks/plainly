package dev.plainly.launcher.gallery

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneOffset

class GridTest {
    private fun item(id: Long, month: Int) =
        MediaItem(id, LocalDate.of(2026, month, 5).atTime(12, 0).toEpochSecond(ZoneOffset.UTC) * 1000 + id, "Camera", false)

    @Test fun fourSizes() {
        assertEquals(listOf(2, 3, 5, 9), (0..3).map { columns(it, 3) })
    }

    @Test fun months() {
        val months = byMonth(listOf(item(1, 11), item(2, 12), item(3, 12)), ZoneOffset.UTC)
        assertEquals(listOf(LocalDate.of(2026, 12, 1), LocalDate.of(2026, 11, 1)), months.map { it.first })
        val today = LocalDate.of(2026, 12, 29)
        assertEquals("November", monthLabel(months[1].first, today))
        assertEquals("December 2025", monthLabel(LocalDate.of(2025, 12, 1), today))
    }

    @Test fun rangeEitherWayAndBack() {
        val order = listOf(1L, 2L, 3L, 4L)
        assertEquals(setOf(2L, 3L, 4L), dragged(emptySet(), order, 2, 4))
        assertEquals(setOf(1L, 2L), dragged(emptySet(), order, 2, 1))
        assertEquals(setOf(4L, 2L), dragged(setOf(4L), order, 2, 2))
    }

    @Test fun onlyPhotoFoldersAndTheNewestWins() {
        fun at(id: Long, taken: Long, album: String, folder: String, trashed: Boolean = false) =
            MediaItem(id, taken, album, false, trashed = trashed, folder = folder)
        val targets = targets(
            listOf(
                at(1, 1, "Camera", "Pictures/Camera/"), at(2, 2, "Camera", "DCIM/Camera/"),
                at(3, 3, "Download", "Download/"), at(4, 4, "Old", "Pictures/Old/", trashed = true),
            ),
        )
        assertEquals(listOf(Target("Camera", "DCIM/Camera/")), targets)
        assertEquals("Pictures/Trip/", newTarget("Trip").folder)
    }
}
