package dev.plainly.launcher.gallery

import org.junit.Assert.*
import org.junit.Test

class FileJobsTest {
    private fun finish() {
        val end = System.currentTimeMillis() + 5000
        while (FileJobs.doing != null && System.currentTimeMillis() < end) Thread.sleep(10)
    }

    @Test fun saysWhatDidNotGoAndRunsOneAtATime() {
        val gate = java.util.concurrent.CountDownLatch(1)
        assertTrue(FileJobs.start("Copying 3 items…", "copied") { gate.await(); 2 })
        assertEquals("Copying 3 items…", FileJobs.doing)
        assertFalse(FileJobs.start("Copying 1 item…", "copied") { 0 })
        val before = FileJobs.finished
        gate.countDown()
        finish()
        assertEquals("2 items could not be copied.", FileJobs.failed)
        assertEquals(before + 1, FileJobs.finished)
    }
}
