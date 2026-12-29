package dev.plainly.launcher.habits

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.plainly.launcher.clock.RightsRow
import dev.plainly.launcher.clock.TimeEntry
import dev.plainly.launcher.clock.clockTime
import dev.plainly.launcher.clock.dayName
import dev.plainly.launcher.clock.rememberRights
import dev.plainly.launcher.ui.*
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.TextStyle
import java.time.temporal.WeekFields
import java.util.Locale

private const val NONE = -1
private const val NEW = 0
private val ideas = listOf("Drink water", "Walk", "Read", "Stretch")

@Composable
fun HabitsScreen(habits: List<Habit>, today: LocalDate, onChange: (List<Habit>) -> Unit) {
    var open by rememberSaveable { mutableIntStateOf(NONE) }
    if (open != NONE) {
        val habit = habits.firstOrNull { it.id == open }
        return HabitPage(
            habit ?: Habit((habits.maxOfOrNull { it.id } ?: 0) + 1, ""),
            onSave = { next -> onChange(if (habit == null) habits + next else habits.map { if (it.id == next.id) next else it }); open = NONE },
            onDelete = if (habit == null) null else { { onChange(habits - habit); open = NONE } },
        ) { open = NONE }
    }
    val week = remember(today) {
        val first = today.with(WeekFields.of(Locale.getDefault()).dayOfWeek(), 1)
        (0L..6L).map(first::plusDays)
    }
    Page(
        t("Habits"),
        if (habits.isEmpty()) t("Things you want to do every day.") else t("%d of %d done today", habits.count { today.toEpochDay() in it.done }, habits.size),
        bar = { Bar { BackButton(); MainDot(Glyph.PLUS, t("New habit")) { open = NEW } } },
    ) {
        habits.forEachIndexed { index, habit ->
            if (index > 0) Hairline()
            Row(Modifier.fillMaxWidth().padding(start = 24.dp, end = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(habit.name, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    val streak = habit.streak(today)
                    if (streak > 1) Detail(t("%d days in a row", streak), maxLines = 1)
                }
                BarButton(Glyph.MORE, t("Change %s", habit.name)) { open = habit.id }
            }
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
                week.forEach { day ->
                    Day(day, day.toEpochDay() in habit.done, day == today, enabled = !day.isAfter(today), habit.name, Modifier.weight(1f)) {
                        onChange(habits.map { if (it.id == habit.id) it.ticked(day) else it })
                    }
                }
            }
        }
    }
}

@Composable
private fun Day(day: LocalDate, done: Boolean, today: Boolean, enabled: Boolean, name: String, modifier: Modifier, onTick: () -> Unit) {
    val label = "$name, ${if (today) t("Today") else dayName(day.dayOfWeek.value, TextStyle.FULL)}"
    Column(
        modifier.toggleable(done, enabled = enabled, role = Role.Checkbox) { onTick() }.semantics(mergeDescendants = true) { contentDescription = label }
            .alpha(if (enabled) 1f else 0.4f).padding(vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            dayName(day.dayOfWeek.value, TextStyle.NARROW), style = MaterialTheme.typography.bodyMedium,
            color = if (today) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
            fontWeight = if (today) FontWeight.Bold else FontWeight.Normal,
        )
        Box(
            Modifier.padding(top = 4.dp).size(32.dp).background(if (done) Ember else MaterialTheme.colorScheme.surface, CircleShape)
                .border(if (today) 2.dp else 1.dp, if (done) Ember else if (today) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.outline, CircleShape),
            Alignment.Center,
        ) { if (done) LineIcon(Glyph.CHECK, 20.dp, color = OnEmber) }
    }
}

@Composable
private fun HabitPage(habit: Habit, onSave: (Habit) -> Unit, onDelete: (() -> Unit)?, onBack: () -> Unit) {
    val context = LocalContext.current
    val rights = rememberRights(fullScreen = false)
    var name by rememberSaveable { mutableStateOf(habit.name) }
    var remind by rememberSaveable { mutableStateOf(habit.remind) }
    var timing by rememberSaveable { mutableStateOf(false) }
    var asking by remember { mutableStateOf(false) }
    if (timing) return TimeEntry(t("Remind me"), remind?.let { LocalTime.ofSecondOfDay(it * 60L) }, null, onBack = { timing = false }) { time, _ ->
        remind = time.hour * 60 + time.minute
        timing = false
        rights.askFirst()
    }
    BackHandler(onBack = onBack)
    Page(
        if (onDelete == null) t("New habit") else habit.name,
        bar = {
            Bar {
                BarButton(Glyph.BACK, t("Back"), onClick = onBack)
                if (onDelete != null) BarButton(Glyph.TRASH, t("Delete habit")) { asking = true }
                MainDot(Glyph.CHECK, t("Save"), enabled = name.isNotBlank()) { onSave(habit.copy(name = name.trim(), remind = remind)) }
            }
        },
    ) {
        LineField(name, t("Name")) { name = it.take(40) }
        if (name.isEmpty()) Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = 8.dp)) {
            ideas.forEach { idea -> BarText(t(idea)) { name = t(idea) } }
        }
        Spacer(Modifier.height(12.dp))
        val at = remind?.let { LocalDate.now().atTime(LocalTime.ofSecondOfDay(it * 60L)).atZone(ZoneId.systemDefault()).toInstant() }
        TextRow(t("Remind me"), at?.let { clockTime(context, it) } ?: t("Off")) { timing = true }
        if (remind != null) {
            TextRow(t("Remove reminder")) { remind = null }
            RightsRow(rights, t("remind you"))
        }
    }
    if (asking && onDelete != null) NoticeDialog(Notice(t("Delete this habit and all its days?"), t("Delete"), other = t("Cancel"), run = onDelete)) { asking = false }
}
