package dev.plainly.launcher.ui

import androidx.compose.ui.platform.LocalConfiguration
import dev.plainly.launcher.layout.homeLook
import dev.plainly.launcher.layout.isPerson
import dev.plainly.launcher.layout.Person
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.input.pointer.AwaitPointerEventScope
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.plainly.launcher.apps.AppEntry
import dev.plainly.launcher.canUninstall
import dev.plainly.launcher.gesture.Gesture
import dev.plainly.launcher.gesture.Swipe
import dev.plainly.launcher.gesture.classifySwipe
import dev.plainly.launcher.gesture.gestureFor
import dev.plainly.launcher.layout.DOCK_SIZE
import dev.plainly.launcher.layout.HomeLayout
import dev.plainly.launcher.layout.Widget
import dev.plainly.launcher.layout.WidgetKind
import dev.plainly.launcher.layout.arrange
import dev.plainly.launcher.layout.isWidget
import dev.plainly.launcher.layout.isFolder
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

/** A row of icons; on a short screen rows close up a little so three still fit. */
private val ROW_HEIGHT = 100.dp
private val TIGHT_ROW = 88.dp

private data class Drag(val key: String, val start: Offset, val position: Offset)

@Composable
fun HomeScreen(
    layout: HomeLayout,
    apps: Map<String, AppEntry>,
    icons: AppIcons,
    date: String,
    time: String,
    /** With where the icon is, so the app can grow out of it. */
    onLaunch: (AppEntry, Rect?) -> Unit,
    onLayout: (HomeLayout) -> Unit,
    onAppInfo: (AppEntry) -> Unit,
    onUninstall: (AppEntry) -> Unit,
    onOpenDrawer: () -> Unit,
    onGesture: (Gesture) -> Unit,
    onOpenSettings: () -> Unit,
    /** How far an upward finger has pulled the drawer, 0 to 1. */
    onDrawerDrag: (Float) -> Unit = {},
    /** Text colour over the wallpaper; null when home has a plain background. */
    onWallpaper: Color? = null,
    /** The large date and time. */
    clock: Boolean = true,
    /** How much of the day is over, 0 to 1. */
    day: Float = 0f,
    /** One line under the clock. */
    note: String? = null,
    onSearch: () -> Unit = onOpenDrawer,
    /** Calls someone on home, or else writes to them. */
    onPerson: (Person, call: Boolean) -> Unit = { _, _ -> },
    /** An app's own actions, asked for when its menu opens. */
    shortcuts: (AppEntry) -> List<MenuAction> = { emptyList() },
    /** Draws a widget's content into the space it takes. */
    widget: @Composable (String, Widget) -> Unit = { _, _ -> },
    /** Extra actions for a widget's menu, such as choosing its photo. */
    widgetActions: (String, Widget) -> List<MenuAction> = { _, _ -> emptyList() },
) {
    val density = LocalDensity.current
    // Screen positions of every icon and of the two drop areas, in root coordinates.
    val cells = remember { mutableStateMapOf<String, Rect>() }
    var grid by remember { mutableStateOf(Rect.Zero) }
    val rowHeight = with(density) { if (grid.height > 0 && grid.height.toDp() < ROW_HEIGHT * 3) maxOf(TIGHT_ROW, grid.height.toDp() / 3) else ROW_HEIGHT }
    val rowPx = with(density) { rowHeight.toPx() }
    val rows = ((grid.height + 1) / rowPx).toInt().coerceAtLeast(1)
    val perPage = rows * homeLook.columns
    // Held sideways a tablet has fewer rows. That is only shown, not kept, so turning it back finds everything in its place.
    val sideways = LocalConfiguration.current.run { screenWidthDp > screenHeightDp }
    @Suppress("NAME_SHADOWING")
    val layout = if (sideways && rows >= 3) remember(layout, perPage) { layout.repack(perPage) } else layout
    var dock by remember { mutableStateOf(Rect.Zero) }
    var origin by remember { mutableStateOf(Offset.Zero) }
    var drag by remember { mutableStateOf<Drag?>(null) }
    // While dragging there is one spare page to drop an icon on.
    val pager = rememberPagerState { layout.pages.size + if (drag != null) 1 else 0 }
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current
    val drawerDrag by rememberUpdatedState(onDrawerDrag)
    val textColor = onWallpaper ?: MaterialTheme.colorScheme.onBackground
    val secondary = onWallpaper ?: MaterialTheme.colorScheme.onSurfaceVariant
    val shadow = onWallpaper?.let {
        Shadow((if (it.luminance() > 0.5f) Color.Black else Color.White).copy(alpha = 0.45f), blurRadius = 8f)
    }
    var menuFor by remember { mutableStateOf<String?>(null) }
    var openFolder by remember { mutableStateOf<String?>(null) }
    val onIcon = with(density) { 24.dp.toPx() }
    val iconCentre = with(density) { homeLook.size.dp.dp.toPx() / 2 }
    val slop = with(density) { 16.dp.toPx() }

    val gesture by rememberUpdatedState(onGesture)
    val openDrawer by rememberUpdatedState(onOpenDrawer)
    val current by rememberUpdatedState(layout)
    val currentPerPage by rememberUpdatedState(perPage)

    fun keyAt(point: Offset): String? {
        val visible = current.pages.getOrNull(pager.currentPage).orEmpty() + current.dock
        return visible.firstOrNull { cells[it]?.contains(point) == true }
    }

    fun drop(d: Drag) {
        val at = d.position
        // Onto the middle of another icon: a folder.
        val visible = current.pages.getOrNull(pager.currentPage).orEmpty() + current.dock
        val target = visible.firstOrNull { key ->
            key != d.key && cells[key]?.let { (at - Offset(it.center.x, it.top + iconCentre)).getDistance() < onIcon } == true
        }
        if (target != null && !isFolder(d.key) && !isWidget(d.key) && !isWidget(target) && !isPerson(d.key) && !isPerson(target)) {
            onLayout(current.merge(d.key, target))
            return
        }
        if (at.y >= dock.top) {
            if (isWidget(d.key)) return
            val index = ((at.x - dock.left) / (dock.width / DOCK_SIZE)).toInt()
            onLayout(current.moveToDock(d.key, index))
        } else if (grid.width > 0) {
            val column = ((at.x - grid.left) / (grid.width / homeLook.columns)).toInt().coerceIn(0, homeLook.columns - 1)
            val row = ((at.y - grid.top) / rowPx).toInt().coerceIn(0, currentPerPage / homeLook.columns - 1)
            onLayout(current.move(d.key, pager.currentPage, row * homeLook.columns + column, currentPerPage))
        }
    }

    // Holding a dragged icon at a side edge turns the page.
    val edge = drag?.let {
        val zone = with(density) { 28.dp.toPx() }
        if (it.position.x < grid.left + zone) -1 else if (it.position.x > grid.right - zone) 1 else 0
    } ?: 0
    LaunchedEffect(edge) {
        if (edge != 0) {
            delay(600)
            val next = pager.currentPage + edge
            // In its own scope: moving out of the edge must not stop the page halfway.
            if (next in 0 until pager.pageCount) scope.launch { pager.animateScrollToPage(next) }
        }
    }

    // More icons than fit (a smaller screen, or many added at once) spill onto further pages.
    LaunchedEffect(layout, perPage) {
        if (rows >= 3 && !sideways) {
            val next = layout.repack(perPage)
            if (next != layout) onLayout(next)
        }
    }

    // Android's own gesture areas differ between phones; never go below our minimums.
    val gestures = WindowInsets.systemGestures
    val direction = LocalLayoutDirection.current
    val sideInset by rememberUpdatedState(
        maxOf(gestures.getLeft(density, direction), gestures.getRight(density, direction)).toFloat(),
    )
    val bottomGesture by rememberUpdatedState(gestures.getBottom(density).toFloat())

    /** While something is held or its menu is open, the rest steps back. */
    @Composable
    fun fade(key: String?) = animateFloatAsState(
        if (drag?.key == key && key != null) 0.3f else if (menuFor != null && menuFor != key) 0.25f else 1f, Motion.touch(), label = "fade",
    ).value

    @Composable
    fun Item(key: String, label: Boolean, color: Color = Color.Unspecified, itemShadow: Shadow? = null) {
        val app = apps[key]
        val folder = layout.folders[key]
        if (app != null) HomeIcon(
            app.label, label, faded = fade(key), onClick = { onLaunch(app, cells[key]) },
            textColor = color, shadow = itemShadow, onPlaced = { cells[key] = it },
            onHold = { menuFor = key },
            menu = if (menuFor != key) emptyList()
            else shortcuts(app) + menuActions(app, current, onLayout, onAppInfo, onUninstall),
            menuOpen = menuFor == key, onDismiss = { menuFor = null },
        ) { icons.Icon(app, homeLook.size.dp.dp) }
        else if (folder != null) HomeIcon(
            folder.name, label, faded = fade(key), onClick = { openFolder = key },
            textColor = color, shadow = itemShadow, onPlaced = { cells[key] = it },
            onHold = { menuFor = key },
            menu = listOf(
                MenuAction(t("Open"), glyph = Glyph.CHECK) { openFolder = key },
                MenuAction(t("Ungroup"), glyph = Glyph.MOVE) { onLayout(current.ungroup(key)) },
            ),
            menuOpen = menuFor == key, onDismiss = { menuFor = null },
        ) { FolderIcon(folder.apps.mapNotNull { apps[it] }, icons, homeLook.size.dp.dp) }
        else layout.people[key]?.let { person ->
            HomeIcon(
                person.name, label, faded = fade(key), onClick = { menuFor = key },
                textColor = color, shadow = itemShadow, onPlaced = { cells[key] = it },
                onHold = { menuFor = key },
                menu = listOf(
                    MenuAction(t("Call"), glyph = Glyph.PHONE) { onPerson(person, true) },
                    MenuAction(t("Message"), glyph = Glyph.MESSAGE) { onPerson(person, false) },
                    MenuAction(t("Remove from home"), glyph = Glyph.CLOSE) { onLayout(current.remove(key)) },
                ),
                menuOpen = menuFor == key, onDismiss = { menuFor = null },
            ) { PersonTile(person.name, homeLook.size.dp.dp) }
        }
    }

    @Composable
    fun WidgetSlot(key: String, item: Widget) {
        Box(
            Modifier.fillMaxSize().padding(horizontal = 6.dp, vertical = 8.dp)
                .alpha(fade(key))
                .onGloballyPositioned { cells[key] = it.boundsInRoot() }
                .semantics {
                    customActions = listOf(CustomAccessibilityAction(t("Widget options")) { menuFor = key; true })
                },
        ) {
            widget(key, item)
            AppMenu(
                menuFor == key,
                widgetActions(key, item) + listOf(
                    MenuAction(if (item.wide) t("Make smaller") else t("Make wider"), glyph = Glyph.MOVE) { onLayout(current.resize(key)) },
                    MenuAction(t("Remove"), danger = true, glyph = Glyph.TRASH) { onLayout(current.remove(key)) },
                ),
            ) { menuFor = null }
        }
    }

    openFolder?.let { id ->
        val folder = layout.folders[id]
        if (folder == null) openFolder = null
        else FolderDialog(
            folder, folder.apps.mapNotNull { apps[it] }, icons,
            onRename = { onLayout(current.rename(id, it)) },
            onLaunch = { openFolder = null; onLaunch(it, null) },
            onTakeOut = { onLayout(current.takeOut(id, it.key)) },
            onDismiss = { openFolder = null },
        )
    }

    // Everything sits in one Box, so the dragged icon keeps its own size whatever the parent imposes.
    Box(Modifier.fillMaxSize()) {
    Box(
        Modifier
            .fillMaxSize()
            .onGloballyPositioned { origin = it.boundsInRoot().topLeft }
            // Swipes. Watches without consuming, so taps and paging still work.
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                    var last = down.position
                    // Another app's widget may scroll: swipes that start on it are its own.
                    if (current.widgets[keyAt(down.position + origin)]?.kind == WidgetKind.APP) return@awaitEachGesture
                    // Read before the pager moves, so turning a page is not also a gesture.
                    val page = pager.currentPage
                    // The drawer only follows swipes that could open it (not from Android's edges).
                    val canPull = down.position.x > maxOf(24.dp.toPx(), sideInset) &&
                        down.position.x < size.width - maxOf(24.dp.toPx(), sideInset) &&
                        down.position.y < size.height - maxOf(32.dp.toPx(), bottomGesture)
                    var pulling = false
                    var finished = false
                    try {
                        while (true) {
                            val event = awaitPointerEvent(PointerEventPass.Initial)
                            // A second finger means this is not our swipe.
                            if (event.changes.size > 1) return@awaitEachGesture
                            val change = event.changes.firstOrNull { it.id == down.id } ?: return@awaitEachGesture
                            last = change.position
                            if (!change.pressed) {
                                // Released already consumed: Android took the gesture over.
                                if (change.isConsumed) return@awaitEachGesture
                                break
                            }
                            val up = down.position.y - last.y
                            if (!pulling && canPull && drag == null && up > viewConfiguration.touchSlop &&
                                up > abs(last.x - down.position.x)
                            ) pulling = true
                            if (pulling) drawerDrag((up / size.height).coerceIn(0f, 1f))
                        }
                        finished = true
                    } finally {
                        if (pulling && !finished) drawerDrag(0f)
                    }
                    if (drag != null) return@awaitEachGesture
                    val swipe = classifySwipe(
                        down.position.x, down.position.y, last.x - down.position.x, last.y - down.position.y,
                        size.width.toFloat(), size.height.toFloat(),
                        edge = maxOf(24.dp.toPx(), sideInset),
                        bottomInset = maxOf(32.dp.toPx(), bottomGesture),
                        minDistance = 72.dp.toPx(),
                    )
                    if (swipe == Swipe.UP) {
                        openDrawer()
                    } else {
                        if (pulling) drawerDrag(0f)
                        // layout.pages, not the pager: a drag may have left its spare page behind.
                        if (swipe != null) gestureFor(swipe, page, current.pages.size)?.let { gesture(it) }
                    }
                }
            }
            // Double tap on empty space.
            .pointerInput(Unit) {
                awaitEachGesture {
                    fun empty(at: Offset) = keyAt(at + origin) == null
                    val first = awaitFirstDown()
                    if (!empty(first.position) || !awaitTap(first)) return@awaitEachGesture
                    val second = withTimeoutOrNull(viewConfiguration.doubleTapTimeoutMillis) { awaitFirstDown() }
                        ?: return@awaitEachGesture
                    if ((second.position - first.position).getDistance() > 80.dp.toPx()) return@awaitEachGesture
                    if (awaitTap(second)) gesture(Gesture.DOUBLE_TAP)
                }
            }
            // Long press: drag to move, release without moving for the menu.
            // A finger that starts moving first is a swipe, not a long press.
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    // Another app's widget uses its own touches, so look before it does.
                    val held = keyAt(down.position + origin)
                    val pass = if (current.widgets[held]?.kind == WidgetKind.APP) PointerEventPass.Initial
                    else PointerEventPass.Main
                    val abandoned = withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) {
                        while (true) {
                            val event = awaitPointerEvent(pass)
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            if (!change.pressed || change.isConsumed || event.changes.size > 1 ||
                                (change.position - down.position).getDistance() > viewConfiguration.touchSlop
                            ) break
                        }
                        true
                    }
                    if (abandoned != null) return@awaitEachGesture
                    val point = down.position + origin
                    val key = keyAt(point)
                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    if (key == null) {
                        onOpenSettings()
                        return@awaitEachGesture
                    }
                    drag = Drag(key, point, point)
                    var released = false
                    while (true) {
                        val change = awaitPointerEvent(pass).changes.firstOrNull { it.id == down.id } ?: break
                        if (change.isConsumed) break
                        val amount = change.positionChange()
                        change.consume()
                        if (!change.pressed) {
                            released = true
                            break
                        }
                        drag = drag?.let { it.copy(position = it.position + amount) }
                    }
                    if (released) {
                        drag?.let { if ((it.position - it.start).getDistance() < slop) menuFor = it.key else drop(it) }
                    }
                    drag = null
                }
            }
    ) {
        var horizon by remember { mutableFloatStateOf(0f) }
        if (onWallpaper == null) Box(
            Modifier.fillMaxSize().graphicsLayer { translationY = horizon }.background(LocalLook.current.ground),
        )
        Column(Modifier.fillMaxSize().systemBarsPadding()) {
            val quiet = Modifier.alpha(fade(null))
            if (!clock) Spacer(Modifier.height(20.dp))
            else {
                Column(quiet.padding(start = 28.dp, end = 28.dp, top = 20.dp)) {
                    val shaded = LocalTextStyle.current.copy(shadow = shadow)
                    Text(date, color = secondary, style = shaded, maxLines = 1)
                    Huge(time, color = textColor, shadow = shadow)
                    Text(note.orEmpty(), Modifier.padding(top = 10.dp), color = textColor, style = shaded, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Horizon(
                    day,
                    quiet.padding(top = 14.dp).onGloballyPositioned { horizon = it.boundsInRoot().center.y - origin.y }
                        .semantics { contentDescription = t("%s%% of the day has passed", (day * 100).roundToInt()) },
                    line = onWallpaper,
                )
                Spacer(Modifier.height(20.dp))
            }
            HorizontalPager(
                state = pager,
                userScrollEnabled = drag == null,
                modifier = Modifier.weight(1f).fillMaxWidth().padding(horizontal = 20.dp)
                    .onGloballyPositioned { grid = it.boundsInRoot() },
                verticalAlignment = Alignment.Top,
            ) { page ->
                BoxWithConstraints(Modifier.fillMaxSize()) {
                    val cell = maxWidth / homeLook.columns
                    arrange(layout.pages.getOrNull(page).orEmpty(), layout.widgets, perPage).forEach { at ->
                        key(at.key) {
                            Box(
                                Modifier.offset(cell * at.column, rowHeight * at.row)
                                    .size(cell * at.width, rowHeight * at.height),
                                contentAlignment = Alignment.TopCenter,
                            ) {
                                val item = layout.widgets[at.key]
                                if (item == null) Item(at.key, label = homeLook.names, textColor, shadow)
                                else WidgetSlot(at.key, item)
                            }
                        }
                    }
                }
            }
            Row(
                Modifier.align(Alignment.CenterHorizontally).height(18.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically,
            ) {
                if (layout.pages.size > 1) repeat(layout.pages.size) { page ->
                    Box(
                        Modifier.testTag("dot").size(6.dp)
                            .background(if (page == pager.currentPage) Ember else textColor.copy(alpha = 0.25f), CircleShape),
                    )
                }
            }
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 20.dp).height(76.dp).onGloballyPositioned { dock = it.boundsInRoot() },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                layout.dock.forEach { key ->
                    Box(Modifier.weight(1f), contentAlignment = Alignment.Center) { Item(key, label = false) }
                }
                repeat(DOCK_SIZE - layout.dock.size) { Spacer(Modifier.weight(1f)) }
            }
            Row(
                quiet.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 16.dp).height(56.dp)
                    .soft(CircleShape).clip(CircleShape).background(MaterialTheme.colorScheme.surface)
                    .clickable(onClickLabel = t("Open search"), onClick = onSearch).padding(horizontal = 20.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                LineIcon(Glyph.SEARCH, 22.dp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(
                    t("Search or do a sum"), Modifier.padding(start = 12.dp), color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }

    // The icon that follows the finger.
    drag?.let { d ->
        val half = with(density) { 32.dp.toPx() }
        val follow = Modifier.testTag("dragged")
            .offset { IntOffset((d.position.x - half).roundToInt(), (d.position.y - half).roundToInt()) }
        val app = apps[d.key]
        val folder = layout.folders[d.key]
        if (app != null) icons.Icon(app, 64.dp, follow)
        else if (folder != null) FolderIcon(folder.apps.mapNotNull { apps[it] }, icons, 64.dp, follow)
        else if (d.key in layout.people) PersonTile(layout.people.getValue(d.key).name, 64.dp, follow)
        else if (d.key in layout.widgets) Box(
            follow.size(96.dp, 64.dp).clip(Leaf).background(MaterialTheme.colorScheme.surface.copy(alpha = 0.8f)),
        )
    }
    }
}

/** True if the finger lifts again quickly, without moving and without anything else using it. */
private suspend fun AwaitPointerEventScope.awaitTap(down: PointerInputChange): Boolean =
    withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) {
        var tapped = false
        while (true) {
            val event = awaitPointerEvent()
            val change = event.changes.firstOrNull { it.id == down.id } ?: break
            if (change.isConsumed || event.changes.size > 1 ||
                (change.position - down.position).getDistance() > viewConfiguration.touchSlop
            ) break
            if (!change.pressed) {
                tapped = true
                break
            }
        }
        tapped
    } ?: false

private fun menuActions(
    app: AppEntry,
    layout: HomeLayout,
    onLayout: (HomeLayout) -> Unit,
    onAppInfo: (AppEntry) -> Unit,
    onUninstall: (AppEntry) -> Unit,
) = listOf(
    MenuAction(t("Remove from home"), glyph = Glyph.CLOSE) { onLayout(layout.remove(app.key)) },
    MenuAction(t("App info"), glyph = Glyph.INFO) { onAppInfo(app) },
    MenuAction(t("Uninstall"), danger = true, glyph = Glyph.TRASH) { onUninstall(app) }.takeIf { canUninstall(app) },
).filterNotNull()

@Composable
private fun HomeIcon(
    name: String,
    label: Boolean,
    faded: Float,
    onClick: () -> Unit,
    textColor: Color = Color.Unspecified,
    shadow: Shadow? = null,
    onPlaced: (Rect) -> Unit,
    onHold: () -> Unit,
    menu: List<MenuAction>,
    menuOpen: Boolean,
    onDismiss: () -> Unit,
    icon: @Composable () -> Unit,
) {
    var pressed by remember { mutableStateOf(false) }
    Column(
        Modifier
            .width(80.dp)
            .alpha(faded)
            .onGloballyPositioned { onPlaced(it.boundsInRoot()) }
            .tapOnly(name, { pressed = it }, onClick)
            .semantics { onLongClick { onHold(); true } },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.gives(pressed)) { icon() }
        if (label) {
            Text(
                name, fontSize = 13.sp, lineHeight = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center, modifier = Modifier.padding(top = 8.dp),
                color = textColor, style = LocalTextStyle.current.copy(shadow = shadow),
            )
        }
        AppMenu(menuOpen, menu, onDismiss)
    }
}
