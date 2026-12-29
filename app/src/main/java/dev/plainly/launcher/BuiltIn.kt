package dev.plainly.launcher

import dev.plainly.launcher.ui.t
import dev.plainly.launcher.habits.Habits
import dev.plainly.launcher.notes.Reminders
import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import dev.plainly.launcher.apps.AppEntry
import dev.plainly.launcher.clock.Alarms
import dev.plainly.launcher.clock.NightClock
import dev.plainly.launcher.clock.Nights
import dev.plainly.launcher.clock.Ringer
import dev.plainly.launcher.timer.Timers
import dev.plainly.launcher.ui.Glyph

/** The apps that come with Plainly. Switched off, one has no icon and cannot run. */
enum class BuiltIn(
    private val english: String, private val activity: String, val glyph: Glyph,
    /** What it asks for, in a few words. */
    private val needs: String,
) {
    CALCULATOR("Calculator", "dev.plainly.launcher.calculator.CalculatorActivity", Glyph.CALCULATOR, "Needs nothing"),
    GALLERY("Gallery", "dev.plainly.launcher.gallery.GalleryActivity", Glyph.GALLERY, "Photos and videos, while open"),
    NOTES("Notes", "dev.plainly.launcher.notes.NotesActivity", Glyph.NOTES, "Notifications, for reminders you set"),
    TIMER("Clock", "dev.plainly.launcher.timer.TimerActivity", Glyph.TIMER, "Alarms and notifications, to ring"),
    SCANNER("Scanner", "dev.plainly.launcher.scanner.ScannerActivity", Glyph.SCANNER, "Camera, while open"),
    RECORDER("Recorder", "dev.plainly.launcher.recorder.RecorderActivity", Glyph.RECORDER, "Microphone, while open"),
    FILES("Files", "dev.plainly.launcher.files.FilesActivity", Glyph.FILES, "Your files, while open"),
    CALENDAR("Calendar", "dev.plainly.launcher.calendar.CalendarActivity", Glyph.CALENDAR, "Your calendar, to show it"),
    HABITS("Habits", "dev.plainly.launcher.habits.HabitsActivity", Glyph.HABITS, "Notifications, for reminders you set");

    val label get() = t(english)
    val uses get() = t(needs)

    /** The key its icon has on home. */
    fun key(context: Context) = "${context.packageName}/$activity"

    private fun component(context: Context) = ComponentName(context.packageName, activity)

    fun isOn(context: Context) = context.packageManager.getComponentEnabledSetting(component(context)) ==
        PackageManager.COMPONENT_ENABLED_STATE_ENABLED

    fun set(context: Context, on: Boolean) {
        fun switch(what: ComponentName) = context.packageManager.setComponentEnabledSetting(
            what, if (on) PackageManager.COMPONENT_ENABLED_STATE_ENABLED else PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
            PackageManager.DONT_KILL_APP,
        )
        switch(component(context))
        if (this == NOTES) Reminders.plan(context, (context.applicationContext as PlainlyApp).state.notes)
        if (this == HABITS) Habits.plan(context)
        if (this != TIMER) return
        switch(ComponentName(context, NightClock::class.java))
        // Switched off, its alarms are kept but don't ring.
        if (!on) {
            Ringer.stop(context)
            Timers.list(context).forEach { Timers.remove(context, it.id) }
        }
        Alarms.refresh(context)
        Nights.refresh(context)
    }

    companion object {
        fun of(app: AppEntry) = entries.firstOrNull { it.activity == app.activityName }
        fun matches(app: AppEntry) = of(app) != null
    }
}

/** A built-in app is part of Plainly: "uninstalling" it would remove the launcher. */
fun canUninstall(app: AppEntry) = app.user != null || !BuiltIn.matches(app)
