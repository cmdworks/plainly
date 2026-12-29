package dev.plainly.launcher.gesture

import kotlin.math.abs
import kotlin.math.max

enum class Swipe { UP, DOWN, LEFT, RIGHT }

/** Null when the move is too short or starts where Android's own gestures live. */
fun classifySwipe(
    startX: Float, startY: Float, dx: Float, dy: Float,
    width: Float, height: Float, edge: Float, bottomInset: Float, minDistance: Float,
): Swipe? {
    if (startX < edge || startX > width - edge || startY > height - bottomInset) return null
    if (max(abs(dx), abs(dy)) < minDistance) return null
    return if (abs(dx) > abs(dy)) {
        if (dx < 0) Swipe.LEFT else Swipe.RIGHT
    } else {
        if (dy < 0) Swipe.UP else Swipe.DOWN
    }
}
