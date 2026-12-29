package dev.plainly.launcher.gallery

import dev.plainly.launcher.ui.t
import android.net.Uri
import android.content.ContentUris
import dev.plainly.launcher.ui.BackDot
import dev.plainly.launcher.ui.Bar
import dev.plainly.launcher.ui.BarButton
import dev.plainly.launcher.ui.BarText
import dev.plainly.launcher.ui.Ember
import dev.plainly.launcher.ui.Glyph
import dev.plainly.launcher.ui.LineIcon
import dev.plainly.launcher.ui.OnEmber
import androidx.compose.material3.MaterialTheme
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import dev.plainly.launcher.ui.Notice
import dev.plainly.launcher.ui.NoticeDialog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** One item full screen; swipe for the next, pinch or double tap to zoom a photo. */
@Composable
fun Viewer(
    items: List<MediaItem>,
    start: Int,
    actions: GalleryActions,
    onShown: (MediaItem) -> Unit,
    onClose: () -> Unit,
) {
    val pager = rememberPagerState(start) { items.size }
    var zoomed by remember { mutableStateOf(false) }
    val current = items.getOrNull(pager.currentPage) ?: return
    LaunchedEffect(current.id) { onShown(current) }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var playing by remember { mutableStateOf<MediaItem?>(null) }
    var editing by remember { mutableStateOf<Pair<MediaItem, ImageBitmap>?>(null) }
    var cutting by remember { mutableStateOf<MediaItem?>(null) }
    var saving by remember { mutableStateOf(false) }
    var notice by remember { mutableStateOf<Notice?>(null) }
    val work by rememberUpdatedState(actions)

    fun saved(made: Uri?, video: Boolean) {
        saving = false
        if (made == null) { notice = Notice(if (video) t("The video could not be cut.") else t("The photo could not be saved.")); return }
        editing = null
        cutting = null
        work.edited()
        notice = Notice(
            if (video) t("Saved as a new video. The original is unchanged.") else t("Saved as a new photo. The original is unchanged."),
            t("Share"), other = t("OK"),
        ) { work.share(listOf(MediaItem(ContentUris.parseId(made), 0, "", video))) }
    }
    cutting?.let { video ->
        TrimPage(
            video, saving,
            onSave = { start, end ->
                saving = true
                scope.launch { saved(withContext(Dispatchers.IO) { saveCut(context.applicationContext, video, start, end) }, video = true) }
            },
            onFail = { cutting = null; notice = Notice(t("The video could not be cut.")) },
        ) { if (!saving) cutting = null }
        notice?.let { NoticeDialog(it) { notice = null } }
        return
    }
    playing?.let { video ->
        VideoPlayer(video, onFail = { playing = null; work.openElsewhere(video) }) { playing = null }
        return
    }
    editing?.let { (item, photo) ->
        PhotoEditor(photo, saving, onSave = { edits ->
            saving = true
            scope.launch {
                saved(withContext(Dispatchers.IO) { saveEdited(context.applicationContext, item, edits) }, video = false)
            }
        }) { if (!saving) editing = null }
        notice?.let { NoticeDialog(it) { notice = null } }
        return
    }
    notice?.let { NoticeDialog(it) { notice = null } }

    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        HorizontalPager(pager, Modifier.fillMaxSize(), userScrollEnabled = !zoomed, key = { items[it].id }) { page ->
            Page(items[page], { playing = it }) { zoomed = it }
        }
        Bar(Modifier.align(Alignment.BottomCenter).systemBarsPadding().padding(20.dp)) {
            val one = listOf(current)
            BarButton(Glyph.BACK, t("Back"), onClick = onClose)
            if (current.trashed) {
                BarText(t("Restore")) { actions.restore(one) }
                BarText(t("Delete forever"), danger = true) { actions.deleteForever(one) }
            } else {
                BarButton(Glyph.INFO, t("Info")) {
                    scope.launch { notice = Notice(withContext(Dispatchers.IO) { loadDetails(context, current) }) }
                }
                BarButton(Glyph.SHARE, t("Share")) { actions.share(one) }
                BarButton(
                    Glyph.HEART, if (current.favourite) t("Remove from favourites") else t("Add to favourites"), on = current.favourite,
                ) { actions.favourite(one, !current.favourite) }
                BarButton(Glyph.LIGHT, t("Edit")) {
                    if (current.video) { cutting = current; return@BarButton }
                    scope.launch {
                        val photo = withContext(Dispatchers.IO) { loadPhoto(context, current, 1600, editable = true) }
                        if (photo != null) editing = current to photo else notice = Notice(t("This photo can't be edited."))
                    }
                }
                BarButton(Glyph.TRASH, t("Delete")) { actions.trash(one) }
            }
        }
    }
}

/** A photo or video opened from another app. It is only shown: it isn't ours to change. */
@Composable
fun Opened(item: MediaItem, onElsewhere: () -> Unit) {
    var playing by remember { mutableStateOf(false) }
    if (playing) return VideoPlayer(item, onFail = { playing = false; onElsewhere() }) { playing = false }
    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        Page(item, { playing = true }) {}
        Box(Modifier.align(Alignment.BottomStart).systemBarsPadding().padding(20.dp)) { BackDot() }
    }
}

@Composable
private fun Page(item: MediaItem, onPlay: (MediaItem) -> Unit, onZoomed: (Boolean) -> Unit) {
    val context = LocalContext.current
    var scale by remember { mutableFloatStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }
    val image by produceState(Thumbnails.cached(item), item.id) {
        value = withContext(Dispatchers.IO) {
            if (item.video) Thumbnails.load(context, item) else loadPhoto(context, item, 3000) ?: value
        }
    }

    fun zoomTo(next: Float, pan: Offset, width: Int, height: Int) {
        scale = next.coerceIn(1f, 5f)
        val x = width * (scale - 1) / 2
        val y = height * (scale - 1) / 2
        offset = Offset((offset.x + pan.x).coerceIn(-x, x), (offset.y + pan.y).coerceIn(-y, y))
        onZoomed(scale > 1f)
    }

    Box(
        Modifier.fillMaxSize().clipToBounds()
            .pointerInput(item.id) {
                if (!item.video) detectTapGestures(
                    onDoubleTap = { zoomTo(if (scale > 1f) 1f else 2.5f, Offset.Zero, size.width, size.height) },
                )
            }
            .pointerInput(item.id) {
                if (!item.video) awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    do {
                        val event = awaitPointerEvent()
                        // One finger on an unzoomed photo belongs to the pager.
                        if (event.changes.size > 1 || scale > 1f) {
                            zoomTo(scale * event.calculateZoom(), event.calculatePan(), size.width, size.height)
                            event.changes.forEach { it.consume() }
                        }
                    } while (event.changes.any { it.pressed })
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        image?.let {
            Image(
                it, null, contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize().graphicsLayer {
                    scaleX = scale; scaleY = scale; translationX = offset.x; translationY = offset.y
                },
            )
        }
        if (item.video) Box(
            Modifier.size(76.dp).clip(CircleShape).background(Ember)
                .clickable(role = Role.Button) { onPlay(item) }
                .semantics(mergeDescendants = true) { contentDescription = t("Play") },
            contentAlignment = Alignment.Center,
        ) { LineIcon(Glyph.PLAY, 32.dp, color = OnEmber, fill = OnEmber) }
    }
}
