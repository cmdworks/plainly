package dev.plainly.launcher.gallery

import dev.plainly.launcher.ui.t
import androidx.activity.compose.BackHandler
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

private const val EACH = 4000L

/** The photos to play: those chosen, or with only one chosen, from that one on. */
fun toPlay(shown: List<MediaItem>, chosen: List<MediaItem>): List<MediaItem> =
    (chosen.singleOrNull()?.let { first -> shown.dropWhile { it.id != first.id } } ?: chosen).filterNot { it.video }

/** One photo after another. A tap, Back or leaving the app ends it. */
@Composable
fun Slideshow(items: List<MediaItem>, load: (suspend (MediaItem) -> ImageBitmap?)? = null, onClose: () -> Unit) {
    val context = LocalContext.current
    val close by rememberUpdatedState(onClose)
    var shown by remember { mutableStateOf<ImageBitmap?>(null) }
    BackHandler(onBack = onClose)
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { close() }
    val view = LocalView.current
    DisposableEffect(view) {
        view.keepScreenOn = true
        onDispose { view.keepScreenOn = false }
    }
    LaunchedEffect(items) {
        for (item in items) {
            shown = (if (load != null) load(item) else withContext(Dispatchers.IO) { loadPhoto(context, item, 2400) }) ?: continue
            delay(EACH)
        }
        close()
    }
    Box(Modifier.fillMaxSize().background(Color.Black).clickable(onClickLabel = t("End slideshow"), onClick = onClose)) {
        Crossfade(shown, animationSpec = tween(700), label = "slide") { photo ->
            if (photo != null) Image(photo, t("Slideshow"), Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
        }
    }
}
