package dev.plainly.launcher.calendar

import dev.plainly.launcher.ui.t
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import dev.plainly.launcher.clock.clockTime
import dev.plainly.launcher.clock.dayName
import dev.plainly.launcher.ui.BAR_ROOM
import dev.plainly.launcher.ui.BackButton
import dev.plainly.launcher.ui.Bar
import dev.plainly.launcher.ui.BarText
import dev.plainly.launcher.ui.Detail
import dev.plainly.launcher.ui.Ember
import dev.plainly.launcher.ui.Frame
import dev.plainly.launcher.ui.Glyph
import dev.plainly.launcher.ui.GroupName
import dev.plainly.launcher.ui.Hairline
import dev.plainly.launcher.ui.MainDot
import dev.plainly.launcher.ui.OnEmber
import dev.plainly.launcher.ui.OpenRow
import dev.plainly.launcher.ui.Title
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.time.temporal.WeekFields
import java.util.Locale

/** The page that shows this month; there are as many before it as after. */
private const val NOW = 1200
private val DAY_HEIGHT = 46.dp

/** [load] gives what is on between two days; [version] changes when it should be asked again. */
@Composable
fun CalendarScreen(
    today: LocalDate, version: Int, load: suspend (LocalDate, LocalDate) -> List<Event>, onOpen: (Event) -> Unit, onAdd: (LocalDate) -> Unit,
) {
    val zone = ZoneId.systemDefault()
    val scope = rememberCoroutineScope()
    val opened = rememberSaveable { today.toEpochDay() }
    val base = YearMonth.from(LocalDate.ofEpochDay(opened))
    val pager = rememberPagerState(NOW) { NOW * 2 }
    var chosenDay by rememberSaveable { mutableLongStateOf(opened) }
    val chosen = LocalDate.ofEpochDay(chosenDay)
    fun page(day: LocalDate) = NOW + base.until(YearMonth.from(day), java.time.temporal.ChronoUnit.MONTHS).toInt()
    val month = base.plusMonths((pager.currentPage - NOW).toLong())

    // Another month was swiped to: choose a day in it.
    LaunchedEffect(pager.settledPage) {
        val settled = base.plusMonths((pager.settledPage - NOW).toLong())
        if (YearMonth.from(chosen) != settled) chosenDay = (if (YearMonth.from(today) == settled) today else settled.atDay(1)).toEpochDay()
    }
    // With the months beside it, so their dots are there while swiping.
    val days by produceState(emptyMap<LocalDate, List<Event>>(), pager.settledPage, version) {
        val settled = base.plusMonths((pager.settledPage - NOW).toLong())
        val from = settled.minusMonths(1).atDay(1)
        val to = settled.plusMonths(1).atEndOfMonth()
        value = byDay(load(from, to), from, to, zone)
    }
    Frame(
        bar = {
            Bar {
                BackButton()
                BarText(t("Today")) {
                    chosenDay = today.toEpochDay()
                    scope.launch { pager.animateScrollToPage(page(today)) }
                }
                MainDot(Glyph.PLUS, t("New event")) { onAdd(chosen) }
            }
        },
    ) {
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = BAR_ROOM)) {
            item(key = "month") {
                Title(month.format(DateTimeFormatter.ofPattern("LLLL yyyy")))
                val weekStart = remember { WeekFields.of(Locale.getDefault()).firstDayOfWeek }
                Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp).clearAndSetSemantics {}) {
                    (0L..6L).forEach { Detail(dayName(weekStart.plus(it).value, TextStyle.NARROW), Modifier.weight(1f).wrapContentWidth()) }
                }
                HorizontalPager(pager, Modifier.fillMaxWidth().height(DAY_HEIGHT * 6), verticalAlignment = Alignment.Top) { page ->
                    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
                        monthGrid(base.plusMonths((page - NOW).toLong()), weekStart).forEach { week ->
                            Row(Modifier.fillMaxWidth()) {
                                (0..6).forEach { at ->
                                    val day = week.getOrNull(at)
                                    if (day == null) Spacer(Modifier.weight(1f))
                                    else Day(day, day == today, day == chosen, days[day]?.size ?: 0, Modifier.weight(1f)) { chosenDay = day.toEpochDay() }
                                }
                            }
                        }
                    }
                }
                Hairline()
                GroupName(chosen.format(DateTimeFormatter.ofPattern("EEEE d MMMM")))
                if (days[chosen].isNullOrEmpty()) Detail(t("Nothing planned"), Modifier.padding(24.dp, 8.dp))
            }
            items(days[chosen].orEmpty()) { event ->
                OpenRow(
                    whenLabel(event, chosen, zone), event.title, event.place.ifEmpty { null },
                    Modifier.clickable { onOpen(event) }, metaWidth = 104.dp,
                )
            }
        }
    }
}

@Composable
private fun whenLabel(event: Event, day: LocalDate, zone: ZoneId): String {
    val context = LocalContext.current
    val on = event.days(zone)
    return when {
        event.allDay -> t("All day")
        on.start == day -> clockTime(context, Instant.ofEpochMilli(event.begin))
        on.endInclusive == day -> t("Until %s", clockTime(context, Instant.ofEpochMilli(event.end)))
        else -> t("All day")
    }
}

@Composable
private fun Day(day: LocalDate, today: Boolean, chosen: Boolean, events: Int, modifier: Modifier, onChoose: () -> Unit) = Box(
    modifier.height(DAY_HEIGHT).clip(CircleShape).selectable(chosen, role = Role.Button, onClick = onChoose).semantics(mergeDescendants = true) {
        contentDescription = listOfNotNull(
            day.format(DateTimeFormatter.ofPattern("EEEE d MMMM")), t("today").takeIf { today },
            when (events) { 0 -> null; 1 -> t("1 event"); else -> t("%s events", events) },
        ).joinToString(", ")
    },
    contentAlignment = Alignment.Center,
) {
    if (chosen) Box(Modifier.size(42.dp).background(Ember, CircleShape))
    val colour = when { chosen -> OnEmber; today -> MaterialTheme.colorScheme.primary; else -> MaterialTheme.colorScheme.onSurface }
    Text(
        "${day.dayOfMonth}", Modifier.clearAndSetSemantics {}, colour, textAlign = TextAlign.Center,
        fontWeight = if (chosen || today) FontWeight.SemiBold else FontWeight.Normal,
    )
    if (events > 0) Box(Modifier.align(Alignment.BottomCenter).padding(bottom = 6.dp).size(4.dp).background(if (chosen) OnEmber else Ember, CircleShape))
}
