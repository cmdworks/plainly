package dev.plainly.launcher.calendar

import dev.plainly.launcher.ui.t
import android.Manifest
import android.content.Intent
import android.provider.CalendarContract
import android.provider.CalendarContract.Events
import android.widget.Toast
import androidx.compose.runtime.*
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import dev.plainly.launcher.BuiltInActivity
import dev.plainly.launcher.ui.Allowed
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

/** Shows the phone's own calendars. New events and changes are made in the phone's calendar app. */
class CalendarActivity : BuiltInActivity() {
    @Composable
    override fun Content() = Allowed(
        Manifest.permission.READ_CALENDAR,
        t("Calendar shows the events that are already on your phone, and the next one on your home screen. It changes nothing."),
    ) {
        var version by remember { mutableIntStateOf(0) }
        var today by remember { mutableStateOf(LocalDate.now()) }
        // An event may have been added or changed in the other app.
        LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { today = LocalDate.now(); version++ }
        CalendarScreen(
            today, version,
            load = { from, to -> withContext(Dispatchers.IO) { runCatching { loadEvents(this@CalendarActivity, from, to, ZoneId.systemDefault()) }.getOrDefault(emptyList()) } },
            onOpen = { show(it.view()) },
            onAdd = { day ->
                val hour = if (day == LocalDate.now()) minOf(LocalTime.now().hour + 1, 23) else 9
                val begin = day.atTime(hour, 0).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
                show(
                    Intent(Intent.ACTION_INSERT, Events.CONTENT_URI)
                        .putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, begin).putExtra(CalendarContract.EXTRA_EVENT_END_TIME, begin + 3_600_000),
                )
            },
        )
    }

    private fun show(intent: Intent) {
        runCatching { startActivity(intent) }.onFailure { Toast.makeText(this, t("This phone has no calendar app for that"), Toast.LENGTH_LONG).show() }
    }
}
