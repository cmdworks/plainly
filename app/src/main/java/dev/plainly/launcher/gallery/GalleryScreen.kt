package dev.plainly.launcher.gallery

import dev.plainly.launcher.ui.t
import dev.plainly.launcher.ui.Ask
import dev.plainly.launcher.ui.BAR_ROOM
import dev.plainly.launcher.ui.BackButton
import dev.plainly.launcher.ui.BackDot
import dev.plainly.launcher.ui.Bar
import dev.plainly.launcher.ui.BarButton
import dev.plainly.launcher.ui.BarText
import dev.plainly.launcher.ui.Choice
import dev.plainly.launcher.ui.Detail
import dev.plainly.launcher.ui.Ember
import dev.plainly.launcher.ui.Frame
import dev.plainly.launcher.ui.Glyph
import dev.plainly.launcher.ui.LineIcon
import dev.plainly.launcher.ui.LineSlider
import dev.plainly.launcher.ui.OnEmber
import dev.plainly.launcher.ui.Title
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import kotlinx.coroutines.launch
import java.time.format.DateTimeFormatter
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.platform.LocalDensity
import dev.plainly.launcher.ui.sizeLabel
import dev.plainly.launcher.files.validName
import dev.plainly.launcher.ui.AppMenu
import dev.plainly.launcher.ui.LineField
import dev.plainly.launcher.ui.MainButton
import dev.plainly.launcher.ui.MenuAction
import dev.plainly.launcher.ui.OpenRow
import dev.plainly.launcher.ui.Page
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.ZoneId

/** [items] is null while loading. */
@Composable
fun GalleryScreen(
    access: Access,
    items: List<MediaItem>?,
    onAsk: () -> Unit,
    actions: GalleryActions,
) {
    var showAlbums by rememberSaveable { mutableStateOf(false) }
    var album by rememberSaveable { mutableStateOf<String?>(null) }
    var openId by rememberSaveable { mutableStateOf<Long?>(null) }

    if (access == Access.NONE) {
        Ask(t("Gallery needs to see your photos and videos. They stay on your phone."), t("Allow access"), onAsk)
        return
    }
    val all = items ?: return
    val albums = remember(all) { albums(all) }
    val shown = remember(all, album) { album?.let { name -> albums.firstOrNull { it.name == name }?.items } ?: all.filterNot { it.trashed } }

    var cleaning by rememberSaveable { mutableStateOf(false) }
    if (cleaning) return CleanUp(all, actions.trash) { cleaning = false }
    var playing by remember { mutableStateOf<List<MediaItem>?>(null) }
    playing?.let { return Slideshow(it) { playing = null } }

    var openIndex by rememberSaveable { mutableIntStateOf(0) }
    val found = shown.indexOfFirst { it.id == openId }
    // The one being viewed has gone (deleted): stay in the viewer, on what took its place.
    val start = if (found >= 0 || openId == null) found else minOf(openIndex, shown.lastIndex)
    if (start >= 0) openIndex = start
    if (start >= 0) {
        BackHandler { openId = null }
        Viewer(shown, start, actions, onShown = { openId = it.id }, onClose = { openId = null })
        return
    }
    // Its last item was restored or removed.
    if (album != null && albums.none { it.name == album }) album = null
    if (album != null) BackHandler { album = null }

    var picked by remember { mutableStateOf(emptySet<Long>()) }
    val chosen = shown.filter { it.id in picked }
    // Another app removed everything that was selected.
    if (chosen.isEmpty() && picked.isNotEmpty()) picked = emptySet()
    if (picked.isNotEmpty()) BackHandler { picked = emptySet() }
    fun toggle(item: MediaItem) { picked = if (item.id in picked) picked - item.id else picked + item.id }

    val grid = rememberLazyGridState()
    val today = LocalDate.now()
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("gallery", 0) }
    var level by remember { mutableIntStateOf(prefs.getInt("size", NORMAL_SIZE).coerceIn(0, SMALLEST_SIZE)) }
    fun grouped(size: Int) = ZoneId.systemDefault().let { if (size == SMALLEST_SIZE) byMonth(shown, it) else byDay(shown, it) }
    val days = remember(shown, level == SMALLEST_SIZE) { grouped(level) }
    /** Where each picture on screen is, to find the one under a finger. */
    val places = remember { HashMap<Long, LayoutCoordinates>() }
    var area by remember { mutableStateOf<LayoutCoordinates?>(null) }
    fun placeOf(id: Long) = area?.takeIf { it.isAttached }?.let { box ->
        places[id]?.takeIf { it.isAttached }?.let { box.localBoundingBoxOf(it) }
    }
    fun under(point: Offset) = places.keys.firstOrNull { placeOf(it)?.contains(point) == true }

    // Hold a picture, then slide: everything on the way is selected.
    val order = remember(days) { days.flatMap { day -> day.second.map { it.id } } }
    var from by remember { mutableStateOf(0L) }
    var last by remember { mutableStateOf(0L) }
    var before by remember { mutableStateOf(emptySet<Long>()) }
    var finger by remember { mutableStateOf(Offset.Zero) }
    /** -1 or 1 while the finger is held near the top or bottom, which scrolls. */
    var edge by remember { mutableIntStateOf(0) }
    val density = LocalDensity.current
    fun reach(point: Offset) {
        val to = under(point) ?: return
        if (to == last) return
        last = to
        picked = dragged(before, order, from, to)
    }
    fun hold(point: Offset): Boolean {
        val id = under(point) ?: return false
        before = picked
        from = id
        last = id
        finger = point
        toggle(shown.firstOrNull { it.id == id } ?: return false)
        return true
    }
    fun slide(point: Offset) {
        finger = point
        val height = area?.size?.height ?: return
        edge = with(density) {
            if (point.y < 80.dp.toPx()) -1 else if (point.y > height - (BAR_ROOM + 40.dp).toPx()) 1 else 0
        }
        reach(point)
    }
    LaunchedEffect(edge) {
        var then = withFrameNanos { it }
        while (edge != 0) {
            val now = withFrameNanos { it }
            // By the time passed, so fast screens don't scroll faster.
            grid.scrollBy(with(density) { 720.dp.toPx() } * edge * (now - then) / 1e9f)
            then = now
            reach(finger)
        }
    }
    // Lambdas, not ::hold: references to a local function count as equal, so the first one would stay.
    val holdNow by rememberUpdatedState { point: Offset -> hold(point) }
    val slideNow by rememberUpdatedState { point: Offset -> slide(point) }
    /** True to move the selection, false to copy it, null when neither was chosen. */
    var moving by remember { mutableStateOf<Boolean?>(null) }
    if (chosen.isEmpty()) moving = null
    moving?.let { move ->
        val note = if (move) null else t("Copies may not keep the place a photo was taken.")
        AlbumPage(if (move) t("Move to album") else t("Copy to album"), note, remember(all) { targets(all) }, { moving = null }) { target ->
            (if (move) actions.move else actions.copy)(chosen, target.folder)
            moving = null
            picked = emptySet()
        }
        return
    }
    Frame(
        wide = true,
        bar = {
            fun act(run: (List<MediaItem>) -> Unit) { run(chosen); picked = emptySet() }
            if (chosen.isEmpty() && (shown.size <= SCRUB_FROM || (showAlbums && album == null))) BackDot()
            else Bar {
                if (chosen.isEmpty()) {
                    BackButton()
                    Scrubber(grid, days)
                } else if (album == DELETED) {
                    BarText(t("Restore")) { act(actions.restore) }
                    BarText(t("Delete forever"), danger = true) { act(actions.deleteForever) }
                } else {
                    BarButton(Glyph.CLOSE, t("Cancel")) { picked = emptySet() }
                    BarButton(Glyph.SHARE, t("Share")) { act(actions.share) }
                    val on = !chosen.all { it.favourite }
                    BarButton(Glyph.HEART, if (on) t("Favourite") else t("Unfavourite"), on = !on) { act { actions.favourite(it, on) } }
                    BarButton(Glyph.TRASH, t("Delete")) { act(actions.trash) }
                    var more by remember { mutableStateOf(false) }
                    Box {
                        BarButton(Glyph.MORE, t("More")) { more = true }
                        AppMenu(
                            more,
                            listOf(
                                MenuAction(t("Move to album"), glyph = Glyph.MOVE) { moving = true },
                                MenuAction(t("Copy to album"), glyph = Glyph.COPY) { moving = false },
                            ) + toPlay(shown, chosen).let { photos ->
                                if (photos.isEmpty()) emptyList()
                                else listOf(MenuAction(t("Slideshow"), glyph = Glyph.PLAY) { playing = photos; picked = emptySet() })
                            },
                        ) { more = false }
                    }
                }
            }
        },
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
            val bytes = chosen.sumOf { it.size }
            val selected = t("%s selected", chosen.size) + if (bytes > 0) " · ${sizeLabel(bytes)}" else ""
            Title(if (chosen.isNotEmpty()) selected else album?.let(::albumLabel) ?: t("Gallery"), modifier = Modifier.weight(1f))
            if (album == null && chosen.isEmpty()) Row(Modifier.padding(end = 12.dp, bottom = 12.dp).selectableGroup()) {
                Choice(t("Photos"), !showAlbums) { showAlbums = false }
                Choice(t("Albums"), showAlbums) { showAlbums = true }
            }
        }
        if (access == Access.PARTIAL) Row(
            Modifier.fillMaxWidth().padding(start = 24.dp, end = 12.dp), verticalAlignment = Alignment.CenterVertically,
        ) {
            Detail(t("Only some photos are shown."), Modifier.weight(1f))
            BarText(t("Change"), onClick = onAsk)
        }
        when {
            all.isEmpty() -> Detail(t("No photos yet"), Modifier.padding(horizontal = 24.dp))
            showAlbums && album == null -> LazyVerticalGrid(
                GridCells.Adaptive(150.dp), Modifier.weight(1f), contentPadding = PaddingValues(24.dp, 4.dp, 24.dp, BAR_ROOM),
                horizontalArrangement = Arrangement.spacedBy(16.dp), verticalArrangement = Arrangement.spacedBy(20.dp),
            ) {
                item(key = "clean up", span = { GridItemSpan(maxLineSpan) }) {
                    // Lines up with the pictures, which have the same margin as the row's own.
                    Text(
                        t("Free up space"), Modifier.clickable { cleaning = true }.fillMaxWidth().padding(vertical = 14.dp),
                        fontWeight = FontWeight.Medium, color = MaterialTheme.colorScheme.primary,
                    )
                }
                items(albums, key = { it.name }) { entry ->
                    Column(Modifier.clickable { album = entry.name }) {
                        Thumbnail(entry.items.first(), Modifier.clip(RoundedCornerShape(28.dp, 28.dp, 10.dp, 28.dp)))
                        Text(
                            albumLabel(entry.name), Modifier.padding(top = 10.dp), maxLines = 1, overflow = TextOverflow.Ellipsis,
                            fontWeight = FontWeight.Medium,
                        )
                        Detail("${entry.items.size}")
                    }
                }
            }
            else -> BoxWithConstraints(Modifier.weight(1f)) {
                val base = (maxWidth / 130.dp).toInt().coerceAtLeast(3)
                val count = columns(level, base)
                fun opening(size: Int) = size == NORMAL_SIZE && base == 3
                val shownCells = remember(days, level, base) { cells(days, opening(level)) }
                /** One size smaller or larger, keeping the picture at [point] where it is. */
                fun resize(by: Int, point: Offset) {
                    val next = (level + by).coerceIn(0, SMALLEST_SIZE)
                    if (next == level) return
                    val held = under(point)
                    val top = held?.let(::placeOf)?.top
                    if (held != null && top != null) {
                        val index = cells(grouped(next), opening(next)).indexOfFirst { cell -> cell !is Head && cell.media.any { it.id == held } }
                        if (index >= 0) grid.requestScrollToItem(index, -top.toInt())
                    }
                    level = next
                    prefs.edit().putInt("size", next).apply()
                }
                val resizeNow by rememberUpdatedState { by: Int, point: Offset -> resize(by, point) }
                LazyVerticalGrid(
                    GridCells.Fixed(count), Modifier.fillMaxSize().onGloballyPositioned { area = it }.pinch { by, point -> resizeNow(by, point) }
                        .holdAndSlide({ holdNow(it) }, { slideNow(it) }, { edge = 0 }),
                    state = grid, contentPadding = PaddingValues(bottom = BAR_ROOM),
                    horizontalArrangement = Arrangement.spacedBy(3.dp), verticalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    val photo: @Composable (MediaItem, Modifier) -> Unit = { item, modifier ->
                        // Tiles are used again for other pictures, so a place is dropped with its picture.
                        DisposableEffect(item.id) { onDispose { places.remove(item.id) } }
                        Thumbnail(
                            item,
                            modifier.onGloballyPositioned { places[item.id] = it }
                                .semantics {
                                    customActions = listOf(t("Larger pictures") to -1, t("Smaller pictures") to 1).map { (label, by) ->
                                        CustomAccessibilityAction(label) { resizeNow(by, placeOf(item.id)?.center ?: Offset.Zero); true }
                                    }
                                }
                                .semantics { onLongClick(t("Select")) { toggle(item); true } }
                                .clickable { if (picked.isEmpty()) openId = item.id else toggle(item) },
                            picked = item.id in picked,
                        )
                    }
                    items(shownCells, key = { it.key }, span = { GridItemSpan(if (it is One) 1 else maxLineSpan) }) { cell ->
                        Box(Modifier.animateItem(fadeOutSpec = null)) {
                            when (cell) {
                                is Head -> Row(Modifier.fillMaxWidth().padding(end = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        if (level == SMALLEST_SIZE) monthLabel(cell.date, today) else dayLabel(cell.date, today),
                                        Modifier.weight(1f).padding(24.dp, 14.dp, 24.dp, 10.dp), fontWeight = FontWeight.SemiBold,
                                    )
                                    if (chosen.isNotEmpty()) BarText(t("Select all")) { picked = picked + cell.media.map { it.id } }
                                }
                                is Big -> Opening(cell.media, cell.bigFirst, photo)
                                is One -> photo(cell.item, Modifier)
                            }
                        }
                    }
                }
            }
        }
    }
}

/** Two fingers moving apart or together step through the sizes; one finger still scrolls. */
private fun Modifier.pinch(onStep: (Int, Offset) -> Unit) = pointerInput(Unit) {
    awaitEachGesture {
        awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
        var zoom = 1f
        do {
            val event = awaitPointerEvent(PointerEventPass.Initial)
            if (event.changes.count { it.pressed } > 1) {
                zoom *= event.calculateZoom()
                while (zoom > PINCH_STEP) { zoom /= PINCH_STEP; onStep(-1, event.calculateCentroid()) }
                while (zoom < 1 / PINCH_STEP) { zoom *= PINCH_STEP; onStep(1, event.calculateCentroid()) }
                event.changes.forEach { it.consume() }
            }
        } while (event.changes.any { it.pressed })
    }
}

private const val PINCH_STEP = 1.3f

/**
 * A finger held still for a moment, then slid. It reads events before the grid and the tiles do,
 * so nothing scrolls or opens meanwhile. [onHold] says whether there was a picture to start from.
 */
private fun Modifier.holdAndSlide(onHold: (Offset) -> Boolean, onSlide: (Offset) -> Unit, onEnd: () -> Unit) = pointerInput(Unit) {
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
        // Null when the time ran out: it stayed put.
        val let = withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) {
            do {
                val event = awaitPointerEvent(PointerEventPass.Initial)
                val still = event.changes.size == 1 && event.changes[0].pressed &&
                    (event.changes[0].position - down.position).getDistance() <= viewConfiguration.touchSlop
            } while (still)
        }
        if (let != null || !onHold(down.position)) return@awaitEachGesture
        // A held finger trembles; only a real move selects more or scrolls.
        var sliding = false
        do {
            val event = awaitPointerEvent(PointerEventPass.Initial)
            val held = event.changes.firstOrNull { it.id == down.id && it.pressed }
            // That finger was lifted while another still rests on the screen.
            if (held == null) onEnd() else held.let {
                if ((it.position - down.position).getDistance() > viewConfiguration.touchSlop) sliding = true
                if (sliding) onSlide(it.position)
            }
            event.changes.forEach { it.consume() }
        } while (event.changes.any { it.pressed })
        onEnd()
    }
}
@Composable
private fun AlbumPage(title: String, note: String?, albums: List<Target>, onClose: () -> Unit, onPick: (Target) -> Unit) {
    var name by remember { mutableStateOf<String?>(null) }
    BackHandler { if (name == null) onClose() else name = null }
    Page(title) {
        val typed = name
        if (typed == null) {
            note?.let { Detail(it, Modifier.padding(horizontal = 24.dp)) }
            OpenRow("", t("New album"), modifier = Modifier.clickable { name = "" })
            albums.forEach { OpenRow("", it.name, detail = it.folder.trimEnd('/'), modifier = Modifier.clickable { onPick(it) }) }
        } else {
            LineField(typed, t("Name"), ready = true) { name = it }
            MainButton(t("Save"), Modifier.padding(24.dp, 20.dp), enabled = validName(typed.trim()) && !typed.trim().startsWith(".")) { onPick(newTarget(typed.trim())) }
        }
    }
}

private const val SCRUB_FROM = 40

@Composable
private fun Opening(items: List<MediaItem>, bigFirst: Boolean, photo: @Composable (MediaItem, Modifier) -> Unit) =
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val small = (maxWidth - 6.dp) / 3
        val pair: @Composable () -> Unit = {
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) { items.drop(1).forEach { photo(it, Modifier.width(small)) } }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
            if (!bigFirst) pair()
            photo(items[0], Modifier.width(small * 2 + 3.dp))
            if (bigFirst) pair()
        }
    }

/** The whole gallery on one line, newest at the left. */
@Composable
private fun RowScope.Scrubber(grid: LazyGridState, days: List<Pair<LocalDate, List<MediaItem>>>) {
    val scope = rememberCoroutineScope()
    val at by remember(grid) {
        derivedStateOf { grid.firstVisibleItemIndex.toFloat() / (grid.layoutInfo.totalItemsCount - 1).coerceAtLeast(1) }
    }
    val day by remember(grid, days) {
        derivedStateOf {
            val key = grid.layoutInfo.visibleItemsInfo.firstOrNull { it.key is String }?.key as? String
            days.firstOrNull { (day, media) -> day.toString() == key || "opening ${media.first().id}" == key }?.first
        }
    }
    LineSlider(
        at, { scope.launch { grid.scrollToItem((it * (grid.layoutInfo.totalItemsCount - 1)).toInt().coerceAtLeast(0)) } }, t("Move through time"),
        Modifier.weight(1f),
    )
    Text(
        day?.format(DateTimeFormatter.ofPattern("MMM yy")).orEmpty(), Modifier.widthIn(min = 72.dp).padding(horizontal = 10.dp),
        fontSize = 14.sp, maxLines = 1, textAlign = TextAlign.End,
    )
}

@Composable
internal fun Thumbnail(item: MediaItem, modifier: Modifier = Modifier, picked: Boolean = false) {
    val context = LocalContext.current
    val image by produceState(Thumbnails.cached(item), item.id) {
        value = withContext(Dispatchers.IO) { Thumbnails.load(context, item) }
    }
    Box(
        modifier.aspectRatio(1f).background(MaterialTheme.colorScheme.outlineVariant)
            .semantics(mergeDescendants = true) {
                contentDescription = if (item.video) t("Video") else t("Photo")
                selected = picked
            },
    ) {
        image?.let { Image(it, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
        if (item.video) LineIcon(Glyph.PLAY, 22.dp, Modifier.align(Alignment.BottomEnd).padding(6.dp).requiredSize(22.dp), Color.White, fill = Color.White)
        if (item.favourite) LineIcon(Glyph.HEART, 20.dp, Modifier.align(Alignment.BottomStart).padding(6.dp).requiredSize(20.dp), Color.White, fill = Color.White)
        if (picked) Box(
            Modifier.fillMaxSize().background(OnEmber.copy(alpha = 0.45f)).padding(8.dp),
            contentAlignment = Alignment.TopEnd,
        ) {
            Box(Modifier.size(26.dp).background(Ember, CircleShape), Alignment.Center) { LineIcon(Glyph.CHECK, 18.dp, color = OnEmber) }
        }
    }
}
