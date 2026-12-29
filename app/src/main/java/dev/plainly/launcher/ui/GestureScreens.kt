package dev.plainly.launcher.ui

import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.plainly.launcher.apps.AppEntry
import dev.plainly.launcher.gesture.Gesture
import dev.plainly.launcher.gesture.GestureAction

private fun describe(action: GestureAction, apps: List<AppEntry>) = when (action) {
    is GestureAction.OpenApp -> apps.firstOrNull { it.key == action.key }?.label ?: t("Missing app")
    else -> action.label
}

@Composable
fun GesturesScreen(action: (Gesture) -> GestureAction, apps: List<AppEntry>, onPick: (Gesture) -> Unit) =
    Page(t("Gestures")) {
        Group {
            TextRow(t("Swipe up"), t("App drawer")) {}
            Gesture.entries.forEach { TextRow(it.label, describe(action(it), apps)) { onPick(it) } }
        }
    }

@Composable
fun ActionScreen(gesture: Gesture, current: GestureAction, onPick: (GestureAction) -> Unit, onPickApp: () -> Unit) =
    Page(gesture.label) {
        Group {
            GestureAction.simple.forEach { action -> PickRow(action.label, action == current) { onPick(action) } }
            PickRow(t("Open an app"), current is GestureAction.OpenApp, onClick = onPickApp)
        }
    }

@Composable
fun AppPickScreen(apps: List<AppEntry>, onPick: (AppEntry) -> Unit) = Page(t("Open an app")) {
    Group { apps.forEach { app -> TextRow(app.label) { onPick(app) } } }
}

@Composable
fun PermissionScreen(onAllow: () -> Unit, onDecline: () -> Unit) = Page(t("One permission needed")) {
    Text(
        t("Android only lets an accessibility service lock the screen or open notifications. ") +
            t("Plainly uses its service only to lock the screen or open notifications when you make the gesture. ") +
            t("It reads nothing on your screen, and collects no data and shares none.\n\n") +
            t("On the next screen, choose Plainly and switch it on. If Android says the setting is restricted, open Plainly's App info, tap the three dots and allow restricted settings."),
        Modifier.padding(horizontal = 24.dp),
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Spacer(Modifier.height(24.dp))
    MainButton(t("Agree and open settings"), Modifier.fillMaxWidth().padding(horizontal = 24.dp), onClick = onAllow)
    Spacer(Modifier.height(12.dp))
    PlainButton(t("No, don't use this gesture"), Modifier.fillMaxWidth().padding(horizontal = 24.dp), onClick = onDecline)
}
