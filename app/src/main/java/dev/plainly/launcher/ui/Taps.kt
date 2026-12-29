package dev.plainly.launcher.ui

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.AwaitPointerEventScope
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics

/** A tap that is not also a long press, so the long press can bubble to the home screen. */
fun Modifier.tapOnly(label: String, onPress: (Boolean) -> Unit = {}, run: () -> Unit): Modifier = this
    .semantics(mergeDescendants = true) {
        contentDescription = label
        role = Role.Button
        onClick { run(); true }
    }
    .pointerInput(label, run) {
        awaitEachGesture {
            val down = awaitFirstDown()
            onPress(true)
            val tapped = try { liftsHere(down) } finally { onPress(false) }
            if (tapped) run()
        }
    }

private suspend fun AwaitPointerEventScope.liftsHere(down: PointerInputChange): Boolean {
    while (true) {
        val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: return false
        // A finger that moves is swiping, even if it stays over the icon.
        if (change.isConsumed || (change.position - down.position).getDistance() > viewConfiguration.touchSlop) return false
        if (!change.pressed) {
            if (change.uptimeMillis - down.uptimeMillis >= viewConfiguration.longPressTimeoutMillis) return false
            change.consume()
            return true
        }
    }
}
