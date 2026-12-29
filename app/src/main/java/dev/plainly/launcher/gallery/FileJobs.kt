package dev.plainly.launcher.gallery

import dev.plainly.launcher.ui.t
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/** Copying and moving outlive the screen, so turning the phone or changing the theme loses nothing. */
// shortcut: Android may still end the app during a very large copy after you leave it; a foreground service if that happens.
object FileJobs {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    /** What is being done now, or null. */
    var doing by mutableStateOf<String?>(null)
        private set

    /** What didn't go, until it has been read. */
    var failed by mutableStateOf<String?>(null)

    /** Goes up each time one ends, so the screen reads the photos again. */
    var finished by mutableIntStateOf(0)
        private set

    /** [run] returns how many didn't go. One at a time; false if one is still running. */
    fun start(label: String, done: String, run: () -> Int): Boolean {
        if (doing != null) return false
        doing = label
        scope.launch {
            try {
                val missed = run()
                if (missed > 0) failed = t(if (missed == 1) "%s item could not be $done." else "%s items could not be $done.", missed)
            } finally {
                finished++
                doing = null
            }
        }
        return true
    }
}
