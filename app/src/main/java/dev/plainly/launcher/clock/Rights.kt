package dev.plainly.launcher.clock

import dev.plainly.launcher.ui.t
import android.Manifest
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import dev.plainly.launcher.ui.PlainButton
import dev.plainly.launcher.ui.has
import dev.plainly.launcher.ui.rememberAsk

/** What Android must allow before a clock can be relied on, in the order it is asked. */
enum class Right { NOTIFY, EXACT, FULL_SCREEN }

class Rights(val missing: Right?, val ask: () -> Unit, private val notify: () -> Unit) {
    /** Straight after the first alarm or timer, for the one that Android asks in a small window. */
    fun askFirst() { if (missing == Right.NOTIFY) notify() }
}

private fun missing(context: Context, fullScreen: Boolean) = when {
    Build.VERSION.SDK_INT >= 33 && !context.has(Manifest.permission.POST_NOTIFICATIONS) -> Right.NOTIFY
    !canRingOnTime(context) -> Right.EXACT
    fullScreen && Build.VERSION.SDK_INT >= 34 && !context.getSystemService(NotificationManager::class.java).canUseFullScreenIntent() -> Right.FULL_SCREEN
    else -> null
}

@Composable
fun rememberRights(fullScreen: Boolean): Rights {
    val context = LocalContext.current
    var missing by remember { mutableStateOf(missing(context, fullScreen)) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { missing = missing(context, fullScreen) }
    val notify = rememberAsk(Manifest.permission.POST_NOTIFICATIONS) { missing = missing(context, fullScreen) }
    fun settings(action: String) {
        runCatching { context.startActivity(Intent(action, Uri.fromParts("package", context.packageName, null))) }
    }
    return Rights(
        missing,
        ask = {
            when (missing) {
                Right.NOTIFY -> notify()
                Right.EXACT -> if (Build.VERSION.SDK_INT >= 31) settings(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM)
                Right.FULL_SCREEN -> if (Build.VERSION.SDK_INT >= 34) settings(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT)
                null -> Unit
            }
        },
        notify,
    )
}

/** One thing at a time, and nothing once all is well. */
@Composable
fun RightsRow(rights: Rights, what: String) {
    val (why, button) = when (rights.missing) {
        null -> return
        Right.NOTIFY -> t("To %s, Plainly needs to send notifications.", what) to t("Allow notifications")
        Right.EXACT -> t("To %s, Android wants you to switch on \"Alarms & reminders\" for Plainly. Without it, ringing can be minutes late.", what) to t("Open the switch")
        Right.FULL_SCREEN -> t("To show an alarm over the lock screen, switch on full-screen notifications for Plainly.") to t("Open the switch")
    }
    Column(Modifier.padding(24.dp, 4.dp, 24.dp, 16.dp)) {
        Text(why)
        PlainButton(button, Modifier.padding(top = 12.dp), onClick = rights.ask)
    }
}
