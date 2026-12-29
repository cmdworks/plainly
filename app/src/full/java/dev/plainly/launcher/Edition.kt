package dev.plainly.launcher

import android.accessibilityservice.AccessibilityService

/** What this build can do. The play build has its own. */
object Edition {
    /** Whether a gesture can lock the screen or open notifications, which needs the accessibility service. */
    const val SYSTEM_GESTURES = true

    /** Whether the person has switched the service on. */
    val gesturesAllowed get() = GestureService.instance != null
    fun lock() { GestureService.instance?.performGlobalAction(AccessibilityService.GLOBAL_ACTION_LOCK_SCREEN) }
    fun notifications() { GestureService.instance?.performGlobalAction(AccessibilityService.GLOBAL_ACTION_NOTIFICATIONS) }
}
