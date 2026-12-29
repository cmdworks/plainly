package dev.plainly.launcher.habits

import androidx.compose.runtime.*
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import dev.plainly.launcher.BuiltInActivity
import java.time.LocalDate

class HabitsActivity : BuiltInActivity() {
    @Composable
    override fun Content() {
        var today by remember { mutableStateOf(LocalDate.now()) }
        LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { today = LocalDate.now() }
        HabitsScreen(Habits.list(this), today) { Habits.set(this, it) }
    }
}
