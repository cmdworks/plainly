package dev.plainly.launcher.ui

import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.Velocity
import dev.plainly.launcher.apps.AppEntry
import dev.plainly.launcher.search.phoneNumber
import dev.plainly.launcher.search.sumAnswer
import dev.plainly.launcher.search.unitAnswer
import dev.plainly.launcher.search.Found
import dev.plainly.launcher.canUninstall
import dev.plainly.launcher.apps.indexForLetter
import dev.plainly.launcher.apps.searchApps
import dev.plainly.launcher.apps.sectionLetter
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private val LETTERS = ('A'..'Z').toList() + '#'

@Composable
fun DrawerScreen(
    apps: List<AppEntry>,
    icons: AppIcons,
    focusSearch: Boolean,
    onLaunch: (AppEntry) -> Unit,
    onAddToHome: (AppEntry) -> Unit,
    onAppInfo: (AppEntry) -> Unit,
    onUninstall: (AppEntry) -> Unit,
    /** Finger movement (pixels, down is positive) while pulling the drawer closed. */
    onPull: (Float) -> Unit = {},
    onPullEnd: (velocity: Float) -> Unit = {},
    onCall: (String) -> Unit = {},
    onWebSearch: (String) -> Unit = {},
    /** The app's own actions, asked for when its menu opens. */
    shortcuts: (AppEntry) -> List<MenuAction> = { emptyList() },
    /** Notes, files and settings for what was typed. */
    onFind: suspend (String) -> List<Found> = { emptyList() },
) {
    var query by remember { mutableStateOf("") }
    var menuFor by remember { mutableStateOf<String?>(null) }
    var picked by remember { mutableStateOf<Char?>(null) }
    val shown = remember(apps, query) { searchApps(apps, query) }
    val find by rememberUpdatedState(onFind)
    // With the words it was found for, so an old answer is never shown under new words.
    val answer by produceState("" to emptyList<Found>(), query) {
        val typed = query.trim()
        if (typed.length < 2) return@produceState
        delay(200)
        value = typed to find(typed)
    }
    val found = answer.second.takeIf { answer.first == query.trim() }.orEmpty()
    val list = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val focus = remember { FocusRequester() }
    LaunchedEffect(focusSearch) { if (focusSearch) focus.requestFocus() }
    LaunchedEffect(query) { list.scrollToItem(0) }
    // Near the end several letters share a screen: the dot stays where it was put until the list is moved.
    val dragged by list.interactionSource.collectIsDraggedAsState()
    LaunchedEffect(dragged) { if (dragged) picked = null }

    val pull by rememberUpdatedState(onPull)
    val pullEnd by rememberUpdatedState(onPullEnd)
    // Once the list is at its top, more downward movement pulls the whole drawer.
    val pulling = remember {
        object : NestedScrollConnection {
            var total = 0f

            private fun move(dy: Float): Offset {
                total = (total + dy).coerceAtLeast(0f)
                pull(dy)
                return Offset(0f, dy)
            }

            override fun onPreScroll(available: Offset, source: NestedScrollSource) =
                if (total > 0f && available.y < 0f) move(available.y) else Offset.Zero

            override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource) =
                if (source == NestedScrollSource.UserInput && available.y > 0f) move(available.y) else Offset.Zero

            override suspend fun onPreFling(available: Velocity): Velocity {
                if (total <= 0f) return Velocity.Zero
                total = 0f
                pullEnd(available.y)
                return available
            }
        }
    }

    val menu: (AppEntry) -> List<MenuAction> = { app ->
        shortcuts(app) + listOfNotNull(
            MenuAction(t("Add to home"), glyph = Glyph.PLUS) { onAddToHome(app) },
            MenuAction(t("App info"), glyph = Glyph.INFO) { onAppInfo(app) },
            MenuAction(t("Uninstall"), danger = true, glyph = Glyph.TRASH) { onUninstall(app) }.takeIf { canUninstall(app) },
        )
    }
    Column(Modifier.fillMaxSize().systemBarsPadding().imePadding().nestedScroll(pulling)) {
        Row(Modifier.weight(1f).fillMaxWidth()) {
            LazyColumn(
                Modifier.weight(1f).fillMaxHeight(), state = list, contentPadding = PaddingValues(top = 20.dp, bottom = 16.dp),
            ) {
                itemsIndexed(shown, key = { _, app -> app.key }) { index, app ->
                    val letter = sectionLetter(app.label)
                    val first = query.isBlank() && (index == 0 || sectionLetter(shown[index - 1].label) != letter)
                    Row(
                        Modifier.fillMaxWidth().heightIn(min = 56.dp)
                            .combinedClickable(onClick = { onLaunch(app) }, onLongClick = { menuFor = app.key })
                            .padding(start = 24.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            if (first) letter.toString() else "", Modifier.width(30.dp), fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        icons.Icon(app, 40.dp, tile = LocalLook.current.ground)
                        Text(
                            app.label, Modifier.padding(start = 16.dp, end = 8.dp), fontFamily = Heading, fontSize = 22.sp,
                            lineHeight = 28.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis,
                        )
                        if (menuFor == app.key) AppMenu(true, menu(app)) { menuFor = null }
                    }
                }
                items(found, key = { it.key }) { item ->
                    Row(
                        Modifier.fillMaxWidth().heightIn(min = 56.dp).clickable(onClick = item.open).padding(start = 54.dp, end = 16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(Modifier.size(40.dp), Alignment.Center) { LineIcon(item.glyph, 26.dp, color = MaterialTheme.colorScheme.onSurface) }
                        Column(Modifier.padding(start = 16.dp)) {
                            Text(item.title, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Detail(item.detail, maxLines = 1)
                        }
                    }
                }
            }
            if (query.isBlank() && shown.isNotEmpty()) Letters(
                at = { picked ?: shown.getOrNull(list.firstVisibleItemIndex)?.let { sectionLetter(it.label) } ?: 'A' },
            ) { letter ->
                picked = letter
                scope.launch { list.scrollToItem(indexForLetter(shown, letter)) }
            }
        }
        if (query.isNotBlank()) Column(Modifier.fillMaxWidth().background(LocalLook.current.ground).padding(vertical = 6.dp)) {
            (sumAnswer(query) ?: unitAnswer(query))?.let { Text("= $it", Modifier.padding(24.dp, 8.dp), style = NumberText.copy(fontSize = 40.sp, lineHeight = 46.sp)) }
            phoneNumber(query)?.let { number -> TextRow(t("Call %s", query.trim())) { onCall(number) } }
            TextRow(t("Search the web")) { onWebSearch(query.trim()) }
        }
        Bar(Modifier.padding(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 16.dp)) {
            BackButton(t("Back to home"))
            PlainField(query, t("Search apps"), Modifier.weight(1f).focusRequester(focus)) { query = it; picked = null }
            if (query.isNotEmpty()) BarButton(Glyph.CLOSE, t("Clear")) { query = "" }
        }
    }
}

/** A to Z beside a line; the dot is at the letter on screen, or under the finger. */
@Composable
private fun Letters(at: () -> Char, onJump: (Char) -> Unit) {
    val jump by rememberUpdatedState(onJump)
    val haptics = LocalHapticFeedback.current
    val current = at()
    val place by animateFloatAsState(LETTERS.indexOf(current).coerceAtLeast(0).toFloat(), Motion.touch(), label = "letter")
    val line = LocalLook.current.rest
    var last by remember { mutableStateOf(current) }
    fun touch(y: Float, height: Int) {
        val letter = LETTERS[(y / height * LETTERS.size).toInt().coerceIn(0, LETTERS.lastIndex)]
        if (letter != last) haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
        last = letter
        jump(letter)
    }
    Row(
        Modifier.width(56.dp).testTag("letters").fillMaxHeight().padding(vertical = 16.dp)
            .pointerInput(Unit) { detectTapGestures { touch(it.y, size.height) } }
            .pointerInput(Unit) { detectVerticalDragGestures { change, _ -> touch(change.position.y, size.height) } },
    ) {
        Canvas(Modifier.weight(1f).fillMaxHeight()) {
            val step = size.height / LETTERS.size
            val x = size.width - 14.dp.toPx()
            drawLine(line, Offset(x, step / 2), Offset(x, size.height - step / 2), 2.dp.toPx())
            drawCircle(Ember, 9.dp.toPx(), Offset(x, (place + 0.5f) * step))
        }
        Column(Modifier.width(24.dp).fillMaxHeight(), horizontalAlignment = Alignment.CenterHorizontally) {
            LETTERS.forEach { letter ->
                Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                    Text(
                        letter.toString(), fontSize = 12.sp, lineHeight = 12.sp, fontWeight = FontWeight.SemiBold,
                        color = if (letter == current) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}
