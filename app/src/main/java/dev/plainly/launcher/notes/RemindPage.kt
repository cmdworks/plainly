package dev.plainly.launcher.notes

import android.text.format.DateUtils
import androidx.activity.compose.BackHandler
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import dev.plainly.launcher.clock.RightsRow
import dev.plainly.launcher.clock.TimeEntry
import dev.plainly.launcher.clock.rememberRights
import dev.plainly.launcher.ui.Hairline
import dev.plainly.launcher.ui.Page
import dev.plainly.launcher.ui.TextRow
import dev.plainly.launcher.ui.t
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZoneOffset

/** The times offered at [now], none of them past. */
fun remindChoices(now: LocalDateTime): List<Pair<String, LocalDateTime>> = listOfNotNull(
    t("In an hour") to now.plusHours(1).withSecond(0).withNano(0),
    (t("This evening") to now.toLocalDate().atTime(18, 0)).takeIf { now.hour < 17 },
    t("Tomorrow morning") to now.toLocalDate().plusDays(1).atTime(9, 0),
)

@Composable
fun remindTime(at: Long): String = DateUtils.formatDateTime(
    LocalContext.current, at,
    DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_SHOW_TIME or DateUtils.FORMAT_SHOW_WEEKDAY or DateUtils.FORMAT_ABBREV_ALL,
)

/** [onPick] gets null to take the reminder away. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun RemindPage(note: Note, onPick: (Long?) -> Unit, onBack: () -> Unit) {
    val rights = rememberRights(fullScreen = false)
    var day by remember { mutableStateOf<LocalDate?>(null) }
    var choosing by remember { mutableStateOf(false) }
    var past by remember { mutableStateOf(false) }
    val zone = ZoneId.systemDefault()
    fun pick(at: LocalDateTime) {
        val time = at.atZone(zone).toInstant().toEpochMilli()
        past = time <= System.currentTimeMillis()
        if (past) { day = null; return }
        rights.askFirst()
        onPick(time)
    }
    BackHandler(onBack = onBack)
    day?.let { on ->
        return TimeEntry(t("What time?"), null, null, onBack = { day = null }) { time, _ -> pick(on.atTime(time)) }
    }
    Page(t("Remind me"), if (past) t("That time has already passed.") else note.remind?.let { remindTime(it) }) {
        remindChoices(LocalDateTime.now()).forEach { (label, at) ->
            TextRow(t(label), remindTime(at.atZone(zone).toInstant().toEpochMilli())) { pick(at) }
        }
        TextRow(t("Choose a day and time")) { choosing = true }
        if (note.remind != null) TextRow(t("Remove reminder")) { onPick(null) }
        if (rights.missing != null) Hairline()
        RightsRow(rights, t("remind you"))
    }
    if (choosing) {
        val state = rememberDatePickerState(LocalDate.now().atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli())
        DatePickerDialog(
            onDismissRequest = { choosing = false },
            confirmButton = {
                TextButton({
                    day = state.selectedDateMillis?.let { Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate() }
                    choosing = false
                }) { Text(t("OK")) }
            },
            dismissButton = { TextButton({ choosing = false }) { Text(t("Cancel")) } },
        ) { DatePicker(state) }
    }
}
