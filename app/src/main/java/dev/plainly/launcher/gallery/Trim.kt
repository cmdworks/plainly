package dev.plainly.launcher.gallery

import android.annotation.SuppressLint
import android.content.Context
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.media.MediaMuxer
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import android.widget.VideoView
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import dev.plainly.launcher.ui.*
import kotlinx.coroutines.delay
import java.nio.ByteBuffer

private const val SHORTEST = 1000f

/** Moves one end to [to] and keeps at least a second between them. */
fun moveCut(cut: ClosedFloatingPointRange<Float>, start: Boolean, to: Float, length: Float) =
    if (start) to.coerceIn(0f, (cut.endInclusive - SHORTEST).coerceAtLeast(0f))..cut.endInclusive
    else cut.start..to.coerceIn((cut.start + SHORTEST).coerceAtMost(length), length)

@Composable
fun TrimPage(item: MediaItem, busy: Boolean, onSave: (Long, Long) -> Unit, onFail: () -> Unit, onClose: () -> Unit) {
    var view by remember { mutableStateOf<VideoView?>(null) }
    var length by remember { mutableFloatStateOf(0f) }
    var cut by remember { mutableStateOf(0f..0f) }
    var playing by remember { mutableStateOf(false) }
    val fail by rememberUpdatedState(onFail)
    BackHandler(onBack = onClose)
    LaunchedEffect(playing) {
        while (playing) {
            delay(100)
            if ((view?.currentPosition ?: 0) >= cut.endInclusive) { view?.pause(); playing = false }
        }
    }
    LifecycleEventEffect(Lifecycle.Event.ON_PAUSE) { view?.pause(); playing = false }
    fun move(start: Boolean, to: Float) {
        view?.pause()
        playing = false
        cut = moveCut(cut, start, to, length)
        view?.seekTo((if (start) cut.start else cut.endInclusive).toInt())
    }
    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).systemBarsPadding()) {
        Box(Modifier.weight(1f).fillMaxWidth().padding(24.dp), Alignment.Center) {
            AndroidView(
                factory = { context ->
                    VideoView(context).apply {
                        setOnPreparedListener {
                            if (length == 0f) { length = it.duration.coerceAtLeast(0).toFloat(); cut = 0f..length }
                            seekTo(cut.start.toInt().coerceAtLeast(1))
                        }
                        setOnCompletionListener { playing = false }
                        setOnErrorListener { _, _, _ -> fail(); true }
                        setVideoURI(item.uri())
                        view = this
                    }
                },
                onRelease = { it.stopPlayback() },
            )
        }
        listOf(true, false).forEach { start ->
            val at = if (start) cut.start else cut.endInclusive
            Row(Modifier.fillMaxWidth().padding(horizontal = 24.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(t(if (start) t("Start") else t("End")), Modifier.width(56.dp))
                LineSlider(at, { move(start, it) }, t(if (start) t("Start") else t("End")), Modifier.weight(1f), range = 0f..length.coerceAtLeast(1f))
                Text(timeLabel(at.toLong()), Modifier.padding(start = 12.dp), maxLines = 1)
            }
        }
        Detail(t("The cut may begin a moment earlier, so the picture stays as sharp as it was."), Modifier.padding(24.dp, 4.dp))
        Bar(Modifier.padding(20.dp, 12.dp, 20.dp, 20.dp)) {
            BarButton(Glyph.BACK, t("Cancel"), onClick = onClose)
            BarButton(if (playing) Glyph.PAUSE else Glyph.PLAY, if (playing) t("Pause") else t("Play"), enabled = length > 0) {
                playing = !playing
                if (playing) { view?.seekTo(cut.start.toInt()); view?.start() } else view?.pause()
            }
            if (busy) Text(t("Saving…"))
            MainDot(Glyph.CHECK, t("Save a copy"), enabled = !busy && length > SHORTEST && cut != 0f..length) {
                onSave(cut.start.toLong(), cut.endInclusive.toLong())
            }
        }
    }
}

/** Saves the part from [start] to [end], in milliseconds, as a new video. Call off the main thread. */
fun saveCut(context: Context, item: MediaItem, start: Long, end: Long): Uri? =
    saveNew(context, MediaStore.Video.Media.EXTERNAL_CONTENT_URI, "Cut_${System.currentTimeMillis()}.mp4", "video/mp4", Environment.DIRECTORY_MOVIES) { made ->
        context.contentResolver.openFileDescriptor(made, "rw")!!.use { file ->
            val turn = MediaMetadataRetriever().run {
                try {
                    setDataSource(context, item.uri())
                    extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)?.toIntOrNull() ?: 0
                } finally {
                    release()
                }
            }
            val from = MediaExtractor()
            try {
                from.setDataSource(context, item.uri(), null)
                val to = MediaMuxer(file.fileDescriptor, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
                try {
                    to.setOrientationHint(turn)
                    copy(from, to, start * 1000, end * 1000)
                } finally {
                    to.release()
                }
            } finally {
                from.release()
            }
        }
    }

/** Copies picture and sound as they are, so nothing loses quality. */
@SuppressLint("WrongConstant") // The extractor's key frame flag is the codec's.
private fun copy(from: MediaExtractor, to: MediaMuxer, start: Long, end: Long) {
    val tracks = mutableMapOf<Int, Int>()
    var video = -1
    var room = 4 shl 20
    for (i in 0 until from.trackCount) {
        val format = from.getTrackFormat(i)
        val type = format.getString(MediaFormat.KEY_MIME).orEmpty()
        if (!type.startsWith("video/") && !type.startsWith("audio/")) continue
        if (type.startsWith("video/")) video = i
        tracks[i] = to.addTrack(format)
        from.selectTrack(i)
        if (format.containsKey(MediaFormat.KEY_MAX_INPUT_SIZE)) room = maxOf(room, format.getInteger(MediaFormat.KEY_MAX_INPUT_SIZE))
    }
    check(video >= 0)
    from.seekTo(start, MediaExtractor.SEEK_TO_PREVIOUS_SYNC)
    // Only the picture went back to a whole frame. Go there again with the sound, or the video begins silent.
    while (from.sampleTrackIndex != video && from.advance()) Unit
    from.seekTo(from.sampleTime, MediaExtractor.SEEK_TO_PREVIOUS_SYNC)
    to.start()
    val data = ByteBuffer.allocate(room)
    val info = MediaCodec.BufferInfo()
    // The picture can only begin at a whole frame; sound from before that is left out.
    var zero = -1L
    val open = tracks.keys.toMutableSet()
    while (open.isNotEmpty()) {
        val track = from.sampleTrackIndex
        if (track < 0) break
        val time = from.sampleTime
        if (track == video && zero < 0) zero = time
        if (time > end) {
            // Later frames may be needed by earlier ones only in the order they are stored, so a track ends at its first late one.
            from.unselectTrack(track)
            open -= track
            continue
        }
        if (zero in 0..time) {
            info.set(0, from.readSampleData(data, 0), time - zero, if (from.sampleFlags and MediaExtractor.SAMPLE_FLAG_SYNC != 0) MediaCodec.BUFFER_FLAG_KEY_FRAME else 0)
            to.writeSampleData(tracks.getValue(track), data, info)
        }
        from.advance()
    }
    check(zero >= 0)
    to.stop()
}
