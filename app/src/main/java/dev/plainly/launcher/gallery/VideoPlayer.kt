package dev.plainly.launcher.gallery

import dev.plainly.launcher.ui.t
import dev.plainly.launcher.ui.BackButton
import dev.plainly.launcher.ui.Bar
import dev.plainly.launcher.ui.Glyph
import dev.plainly.launcher.ui.LineSlider
import dev.plainly.launcher.ui.MainDot
import androidx.compose.ui.unit.sp
import android.widget.VideoView
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import dev.plainly.launcher.ui.timeLabel
import kotlinx.coroutines.delay

/** Plays one video. [onFail] is for formats the phone can't play this way. */
@Composable
fun VideoPlayer(item: MediaItem, onFail: () -> Unit, onClose: () -> Unit) {
    var view by remember { mutableStateOf<VideoView?>(null) }
    var length by remember { mutableIntStateOf(0) }
    var position by remember { mutableIntStateOf(0) }
    var playing by remember { mutableStateOf(true) }
    var controls by remember { mutableStateOf(true) }
    val fail by rememberUpdatedState(onFail)
    BackHandler(onBack = onClose)

    LaunchedEffect(playing, view) {
        while (playing) {
            view?.let { if (it.isPlaying) position = it.currentPosition }
            delay(250)
        }
    }
    LaunchedEffect(playing, controls) { if (playing && controls) { delay(3000); controls = false } }
    // Leaving the app frees the video; coming back shows the same moment, paused.
    LifecycleEventEffect(Lifecycle.Event.ON_PAUSE) {
        view?.pause()
        playing = false
        controls = true
    }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { view?.seekTo(position) }

    Box(Modifier.fillMaxSize().background(Color.Black), contentAlignment = Alignment.Center) {
        AndroidView(
            factory = { context ->
                VideoView(context).apply {
                    setOnPreparedListener {
                        length = it.duration.coerceAtLeast(0)
                        if (playing) start()
                    }
                    setOnCompletionListener { playing = false; controls = true; position = length }
                    setOnErrorListener { _, _, _ -> fail(); true }
                    setVideoURI(item.uri())
                    view = this
                }
            },
            onRelease = { it.stopPlayback() },
        )
        Box(
            Modifier.fillMaxSize().clickable(remember { MutableInteractionSource() }, null, onClickLabel = t("Show controls")) {
                controls = !controls
            },
        )
        if (controls) {
            Bar(Modifier.align(Alignment.BottomCenter).systemBarsPadding().padding(20.dp)) {
                BackButton()
                LineSlider(
                    position.toFloat(), { position = it.toInt(); view?.seekTo(position) }, t("Position"), Modifier.weight(1f),
                    range = 0f..length.coerceAtLeast(1).toFloat(),
                )
                Text("${timeLabel(position.toLong())} / ${timeLabel(length.toLong())}", Modifier.padding(horizontal = 8.dp), fontSize = 13.sp, maxLines = 1)
                MainDot(if (playing) Glyph.PAUSE else Glyph.PLAY, if (playing) t("Pause") else t("Play")) {
                    playing = !playing
                    if (playing) { if (position >= length) view?.seekTo(0); view?.start() } else view?.pause()
                }
            }
        }
    }
}
