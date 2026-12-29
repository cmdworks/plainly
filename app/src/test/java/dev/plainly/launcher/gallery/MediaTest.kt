package dev.plainly.launcher.gallery

import dev.plainly.launcher.ui.sizeLabel
import dev.plainly.launcher.ui.timeLabel
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneOffset

class MediaTest {
    private fun item(id: Long, day: Int, album: String, video: Boolean = false) =
        MediaItem(id, taken = LocalDate.of(2026, 12, day).atTime(12, 0).toEpochSecond(ZoneOffset.UTC) * 1000 + id, album, video)

    private val items = listOf(item(1, 3, "Camera"), item(2, 5, "Screenshots"), item(3, 5, "Camera", video = true))

    @Test fun newestFirstInDaySections() {
        val days = byDay(items, ZoneOffset.UTC)
        assertEquals(listOf(LocalDate.of(2026, 12, 5), LocalDate.of(2026, 12, 3)), days.map { it.first })
        assertEquals(listOf(3L, 2L), days.first().second.map { it.id })
    }

    @Test fun albumsNewestFirstWithTheirItems() {
        val albums = albums(items)
        assertEquals(listOf("Camera", "Screenshots"), albums.map { it.name })
        assertEquals(listOf(3L, 1L), albums.first().items.map { it.id })
    }

    @Test fun headings() {
        val today = LocalDate.of(2026, 12, 25)
        assertEquals("Today", dayLabel(today, today))
        assertEquals("Yesterday", dayLabel(today.minusDays(1), today))
        assertEquals("3 December", dayLabel(LocalDate.of(2026, 12, 3), today))
        assertEquals("31 December 2025", dayLabel(LocalDate.of(2025, 12, 31), today))
    }

    @Test fun accessFromWhatAndroidGranted() {
        assertEquals(Access.FULL, access(all = true, selected = false))
        assertEquals(Access.PARTIAL, access(all = false, selected = true))
        assertEquals(Access.NONE, access(all = false, selected = false))
    }

    @Test fun sizesReadNaturally() {
        assertEquals("900 B", sizeLabel(900))
        assertEquals("1.5 KB", sizeLabel(1_500))
        assertEquals("12 MB", sizeLabel(12_340_000))
        assertEquals("2.1 GB", sizeLabel(2_100_000_000))
    }

    @Test fun lengthsOfVideos() {
        assertEquals("0:07", timeLabel(7_400))
        assertEquals("12:03", timeLabel(723_000))
        assertEquals("1:00:05", timeLabel(3_605_000))
    }
}
