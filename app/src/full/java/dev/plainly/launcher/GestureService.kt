package dev.plainly.launcher

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.view.accessibility.AccessibilityEvent

/**
 * Only here to lock the screen and open notifications, which Android allows no other way.
 * It asks for no events and cannot read the screen, so it stays idle and uses no battery.
 */
class GestureService : AccessibilityService() {
    override fun onServiceConnected() {
        instance = this
    }

    override fun onUnbind(intent: Intent?): Boolean {
        instance = null
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        instance = null
        super.onDestroy()
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) = Unit

    override fun onInterrupt() = Unit

    companion object {
        /** Set while the person has the service switched on. */
        var instance: GestureService? = null
            private set
    }
}
