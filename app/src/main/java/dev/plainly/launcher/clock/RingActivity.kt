package dev.plainly.launcher.clock

import dev.plainly.launcher.turnOnLargeScreens
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.plainly.launcher.timer.ticking
import dev.plainly.launcher.ui.*
import java.time.Instant
import java.time.ZoneId

/** Shown over the lock screen while an alarm rings. Always dark: someone is waking up. */
class RingActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        turnOnLargeScreens()
        SystemBarStyle.dark(Color.TRANSPARENT).let { enableEdgeToEdge(it, it) }
        setContent {
            val ringing = Ringer.now
            LaunchedEffect(ringing.isEmpty()) { if (ringing.isEmpty()) finish() }
            PlainlyTheme(ThemeMode.DARK) {
                Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    if (ringing.isNotEmpty()) RingScreen(ringing, { Ringer.snooze(this) }) { Ringer.stop(this) }
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        inFront = true
    }

    // Not called when only the screen turns off.
    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        inFront = false
    }

    override fun onDestroy() {
        inFront = false
        super.onDestroy()
    }

    companion object {
        /** Still true while the screen is off: it is there when the screen comes on. */
        var inFront = false
            private set
    }
}

@Composable
fun RingScreen(ringing: List<Alarm>, onSnooze: () -> Unit, onStop: () -> Unit) {
    val now = Instant.ofEpochMilli(ticking(true, 1000) { System.currentTimeMillis() })
    val context = androidx.compose.ui.platform.LocalContext.current
    Skyline(
        dayPassed(now.atZone(ZoneId.systemDefault()).toLocalTime()), {}, skyShare = 0.5f,
        sky = {
            Column(Modifier.weight(1f).fillMaxWidth().padding(28.dp), verticalArrangement = Arrangement.Bottom) {
                Detail(ringing.mapNotNull { it.label.ifBlank { null } }.distinct().joinToString(", ").ifEmpty { t("Alarm") }, maxLines = 2)
                Huge(clockTime(context, now))
            }
        },
    ) {
        Column(Modifier.fillMaxSize().padding(24.dp, 24.dp, 24.dp, 32.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            // The larger one is the one that is safe to hit half asleep.
            PlainButton(t("Snooze %s min", ringing.maxOf { it.snooze }), Modifier.fillMaxWidth().weight(1f)) { onSnooze() }
            MainButton(t("Stop"), Modifier.fillMaxWidth().height(72.dp)) { onStop() }
        }
    }
}
