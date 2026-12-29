package dev.plainly.launcher.clock

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import dev.plainly.launcher.timer.Sky
import dev.plainly.launcher.timer.ticking
import dev.plainly.launcher.ui.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import kotlin.math.abs
import kotlin.math.roundToInt

private const val STEP = 15 * 60L

@Composable
fun WorldPage(tabs: @Composable () -> Unit) {
    val context = LocalContext.current
    val cities = World.cities(context)
    val here = ZoneId.systemDefault()
    var adding by rememberSaveable { mutableStateOf(false) }
    /** Quarters of an hour from now. */
    var moved by rememberSaveable { mutableIntStateOf(0) }
    val now = Instant.ofEpochMilli(ticking(true, 1000) { System.currentTimeMillis() }).plusSeconds(moved * STEP)
    if (adding) return CityPick({ adding = false }) { World.set(context, cities + it); adding = false }

    Skyline(
        dayPassed(now.atZone(here).toLocalTime()),
        { Bar { BackButton(); if (moved != 0) BarText(t("Now")) { moved = 0 }; MainDot(Glyph.PLUS, t("Add a city")) { adding = true } } },
        sky = {
            tabs()
            Sky(t("Here")) {
                Huge(clockIn(context, now, here))
                Text(movedLabel(moved), Modifier.padding(top = 6.dp))
            }
        },
    ) {
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = BAR_ROOM)) {
            if (cities.isEmpty()) item(key = "none") { Detail(t("Add a city to see its time."), Modifier.padding(24.dp, 8.dp)) }
            else item(key = "move") {
                LineSlider(
                    moved.toFloat(), { moved = it.roundToInt() }, t("Move the time"), Modifier.fillMaxWidth().padding(horizontal = 24.dp), range = -48f..48f,
                )
            }
            items(cities, key = { it.name + it.zone }) { city -> CityRow(city, now, here, cities) }
        }
    }
}

internal fun movedLabel(quarters: Int): String {
    if (quarters == 0) return t("Now")
    val length = Duration.ofSeconds(abs(quarters) * STEP)
    val parts = listOfNotNull(t("%s h", length.toHours()).takeIf { length.toHours() > 0 }, t("%s min", length.toMinutes() % 60).takeIf { length.toMinutes() % 60 > 0 })
    return parts.joinToString(" ") + if (quarters > 0) t(" later") else t(" earlier")
}

@Composable
private fun CityRow(city: City, now: Instant, here: ZoneId, all: List<City>) {
    val context = LocalContext.current
    val zone = remember(city.zone) { ZoneId.of(city.zone) }
    var menu by remember { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth().padding(start = 24.dp, end = 12.dp, top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f).padding(end = 12.dp)) {
            Text(city.name, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Detail(differenceLabel(zone, here, now), maxLines = 1)
        }
        Text(clockIn(context, now, zone), style = NumberText.copy(fontSize = 30.sp, lineHeight = 34.sp, letterSpacing = (-0.03).em), maxLines = 1)
        Box {
            BarButton(Glyph.MORE, t("More for %s", city.name)) { menu = true }
            AppMenu(
                menu,
                listOfNotNull(
                    MenuAction(t("Move to top"), glyph = Glyph.MOVE) { World.set(context, listOf(city) + (all - city)) }.takeIf { all.first() != city },
                    MenuAction(t("Remove"), danger = true, glyph = Glyph.TRASH) { World.set(context, all - city) },
                ),
            ) { menu = false }
        }
    }
}

@Composable
private fun CityPick(onBack: () -> Unit, onPick: (City) -> Unit) {
    var query by rememberSaveable { mutableStateOf("") }
    val all by produceState(emptyList<City>()) { value = withContext(Dispatchers.Default) { allCities() } }
    val shown = remember(all, query) { all.filter { matches(it, query.trim()) } }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    BackHandler(onBack = onBack)
    Frame(
        bar = {
            Bar {
                BarButton(Glyph.BACK, t("Back"), onClick = onBack)
                PlainField(query, t("City or country"), Modifier.weight(1f).focusRequester(focus)) { query = it }
            }
        },
    ) {
        LazyColumn(contentPadding = PaddingValues(bottom = BAR_ROOM)) {
            item { Title(t("Add a city")) }
            if (all.isNotEmpty() && shown.isEmpty()) item { Detail(t("Not in the list. Try a large city nearby."), Modifier.padding(horizontal = 24.dp)) }
            items(shown, key = { "${it.name}|${it.country}|${it.zone}" }) { city ->
                Column(Modifier.fillMaxWidth().clickable { onPick(city) }.padding(24.dp, 8.dp)) {
                    Text(city.name, fontWeight = FontWeight.Medium)
                    if (city.country.isNotEmpty()) Detail(city.country)
                }
            }
        }
    }
}

/** From the start of any word, with or without accents. */
internal fun matches(city: City, query: String): Boolean {
    if (query.isEmpty()) return true
    fun plain(text: String) = java.text.Normalizer.normalize(text, java.text.Normalizer.Form.NFD).replace(Regex("\\p{Mn}"), "").lowercase()
    val wanted = plain(query)
    return listOf(city.name, city.country).any { " ${plain(it).replace('-', ' ')}".contains(" $wanted") }
}
