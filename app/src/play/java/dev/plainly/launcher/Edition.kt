package dev.plainly.launcher

/** What this build can do. The full build has its own. */
object Edition {
    /** Whether a gesture can lock the screen or open notifications, which needs the accessibility service. */
    const val SYSTEM_GESTURES = false

    val gesturesAllowed get() = false
    fun lock() = Unit
    fun notifications() = Unit
}
