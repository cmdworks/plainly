package dev.plainly.launcher.gesture

import dev.plainly.launcher.ui.t
import dev.plainly.launcher.Edition

/** The gestures a person can change. Swipe up is always the app drawer. */
enum class Gesture(private val english: String, val default: GestureAction) {
    SWIPE_DOWN("Swipe down", GestureAction.Search),
    SWIPE_RIGHT("Swipe right", GestureAction.None),
    SWIPE_LEFT("Swipe left", GestureAction.None),
    DOUBLE_TAP("Double tap", if (Edition.SYSTEM_GESTURES) GestureAction.Lock else GestureAction.None);

    val label get() = t(english)
}

sealed class GestureAction(private val id: String, private val english: String) {
    val label get() = t(english)

    object None : GestureAction("none", "Nothing")
    object Search : GestureAction("search", "Search")
    object Drawer : GestureAction("drawer", "App drawer")
    object Notifications : GestureAction("notifications", "Notifications")
    object Flashlight : GestureAction("flashlight", "Flashlight")
    object Lock : GestureAction("lock", "Lock screen")
    data class OpenApp(val key: String) : GestureAction("app:$key", "Open an app")

    /** Only these need the accessibility service. */
    val needsPermission get() = this == Lock || this == Notifications

    fun encode() = id

    companion object {
        /** The actions that need no further choice. */
        val simple get() = listOf(None, Search, Drawer, Notifications, Flashlight, Lock).filter { Edition.SYSTEM_GESTURES || !it.needsPermission }

        fun decode(text: String?, default: GestureAction): GestureAction = when {
            text == null -> default
            text.startsWith("app:") -> OpenApp(text.removePrefix("app:"))
            else -> simple.firstOrNull { it.id == text } ?: default
        }
    }
}

/** Side swipes belong to the pages first; they only count past the first or last one. */
fun gestureFor(swipe: Swipe, page: Int, pageCount: Int): Gesture? = when (swipe) {
    Swipe.DOWN -> Gesture.SWIPE_DOWN
    Swipe.RIGHT -> Gesture.SWIPE_RIGHT.takeIf { page == 0 }
    Swipe.LEFT -> Gesture.SWIPE_LEFT.takeIf { page == pageCount - 1 }
    Swipe.UP -> null
}
