package dev.plainly.launcher

import android.content.pm.PackageManager
import androidx.test.core.app.ApplicationProvider
import dev.plainly.launcher.gesture.Gesture
import dev.plainly.launcher.gesture.GestureAction
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class PlayGesturesTest {
    @Test fun nothingNeedsTheAccessibilityService() {
        assertTrue(GestureAction.simple.none { it.needsPermission })
        assertEquals(GestureAction.None, Gesture.DOUBLE_TAP.default)
    }

    /** Someone who had the full build, or its backup. */
    @Test fun anOldChoiceToLockBecomesNothing() {
        assertEquals(GestureAction.None, GestureAction.decode("lock", Gesture.DOUBLE_TAP.default))
    }

    /** All photos and all files each need a form in Play Console; docs/release.md says how. */
    @Test fun ofWhatPlayMayRefuseOnlyPhotosAndFilesAreAskedFor() {
        val app = ApplicationProvider.getApplicationContext<PlainlyApp>()
        val info = app.packageManager.getPackageInfo(app.packageName, PackageManager.GET_PERMISSIONS or PackageManager.GET_SERVICES)
        val asked = info.requestedPermissions!!.toList()
        listOf("USE_EXACT_ALARM", "INTERNET", "ACCESSIBILITY", "QUERY_ALL_PACKAGES").forEach { bad ->
            assertTrue("$bad in $asked", asked.none { bad in it })
        }
        assertTrue("$asked", asked.containsAll(listOf("READ_MEDIA_IMAGES", "READ_MEDIA_VIDEO", "READ_MEDIA_VISUAL_USER_SELECTED", "MANAGE_EXTERNAL_STORAGE").map { "android.permission.$it" }))
        assertTrue(info.services!!.none { it.permission == "android.permission.BIND_ACCESSIBILITY_SERVICE" })
    }
}
