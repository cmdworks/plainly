package dev.plainly.launcher.recorder

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import dev.plainly.launcher.ui.*
import java.text.DateFormat
import java.util.Date

data class Clip(val id: Long, val name: String, val made: Long, val length: Long, val size: Long)

/** The recording being made. [level] is loudness, 0 to 1. */
data class Now(val length: Long, val paused: Boolean, val level: Float)

data class Playing(val id: Long, val position: Long, val paused: Boolean)

class RecorderActions(
    val record: () -> Unit = {},
    /** Pause or go on. */
    val pause: () -> Unit = {},
    val stop: () -> Unit = {},
    /** Play, pause or go on. */
    val play: (Clip) -> Unit = {},
    val seek: (Long) -> Unit = {},
    val share: (Clip) -> Unit = {},
    val rename: (Clip, String) -> Unit = { _, _ -> },
    val delete: (Clip) -> Unit = {},
)

@Composable
fun RecorderScreen(clips: List<Clip>, now: Now?, playing: Playing?, actions: RecorderActions) {
    var renaming by remember { mutableStateOf<Clip?>(null) }
    var deleting by remember { mutableStateOf<Clip?>(null) }
    renaming?.let { clip ->
        var name by remember { mutableStateOf(clip.name) }
        BackHandler { renaming = null }
        Page(t("Rename")) {
            LineField(name, t("Name"), ready = true) { name = it.take(80) }
            MainButton(t("Save"), Modifier.padding(24.dp, 20.dp), enabled = name.isNotBlank()) { actions.rename(clip, name.trim()); renaming = null }
        }
        return
    }
    deleting?.let { clip -> NoticeDialog(Notice(t("Delete “%s”? This can't be undone.", clip.name), t("Delete")) { actions.delete(clip) }) { deleting = null } }

    // The loudness of the last few seconds, newest last.
    val wave = remember(now == null) { mutableStateListOf<Float>() }
    LaunchedEffect(now) {
        if (now == null || now.paused) return@LaunchedEffect
        wave += now.level
        if (wave.size > WAVE) wave.removeAt(0)
    }
    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            Column(Modifier.fillMaxWidth().statusBarsPadding().height(if (now == null) 116.dp else 236.dp)) {
                if (now == null) Title(t("Recorder"))
                else {
                    Column(Modifier.padding(start = 28.dp, end = 28.dp, top = 28.dp)) {
                        Detail(if (now.paused) t("Paused") else t("Recording"))
                        Text(timeLabel(now.length), style = NumberText.copy(fontSize = 84.sp, lineHeight = 88.sp, letterSpacing = (-0.045).em), maxLines = 1)
                    }
                    Spacer(Modifier.weight(1f))
                    Wave(wave)
                }
            }
            Box(Modifier.fillMaxWidth().weight(1f).background(LocalLook.current.ground)) {
                LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(top = 30.dp, bottom = BAR_ROOM + 40.dp)) {
                    if (clips.isEmpty()) item { Detail(t("No recordings yet"), Modifier.padding(horizontal = 24.dp)) }
                    items(clips, key = { it.id }) { clip ->
                        ClipRow(
                            clip, playing?.takeIf { it.id == clip.id }, enabled = now == null, actions,
                            onRename = { renaming = clip }, onDelete = { deleting = clip },
                        )
                    }
                }
                Horizon(now?.let { minOf(1f, wave.size.toFloat() / WAVE) }, Modifier.offset(y = (-11).dp))
            }
        }
        Bar(Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(20.dp)) {
            if (now == null) {
                BackButton()
                Text(t("Record"))
                MainDot(Glyph.RECORDER, t("Record"), onClick = actions.record)
            } else {
                BarButton(if (now.paused) Glyph.PLAY else Glyph.PAUSE, if (now.paused) t("Resume") else t("Pause"), onClick = actions.pause)
                Text(t("Saves if you leave"))
                MainDot(Glyph.STOP, t("Stop"), onClick = actions.stop)
            }
        }
    }
}

private const val WAVE = 56

/** It stands on the line below it. */
@Composable
private fun Wave(levels: List<Float>) {
    val ink = MaterialTheme.colorScheme.onSurface
    Canvas(Modifier.fillMaxWidth().height(80.dp)) {
        val step = size.width / WAVE
        levels.forEachIndexed { i, level ->
            val tall = (4.dp.toPx() + level * size.height).coerceAtMost(size.height)
            drawLine(ink, Offset((i + 0.5f) * step, size.height), Offset((i + 0.5f) * step, size.height - tall), 3.dp.toPx(), StrokeCap.Round)
        }
    }
}

@Composable
private fun ClipRow(
    clip: Clip, playing: Playing?, enabled: Boolean, actions: RecorderActions, onRename: () -> Unit, onDelete: () -> Unit,
) {
    var menu by remember { mutableStateOf(false) }
    val sounding = playing != null && !playing.paused
    OpenRow(
        timeLabel(clip.length), clip.name,
        "${DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(clip.made))}, ${sizeLabel(clip.size)}",
        Modifier.clickable(enabled, onClickLabel = t("Play or pause")) { actions.play(clip) },
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            LineIcon(if (sounding) Glyph.PAUSE else Glyph.PLAY, color = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.outline)
            Box {
                BarButton(Glyph.MORE, t("More")) { menu = true }
                AppMenu(
                    menu,
                    listOf(
                        MenuAction(t("Share"), glyph = Glyph.SHARE) { actions.share(clip) }, MenuAction(t("Rename"), glyph = Glyph.TYPE, run = onRename),
                        MenuAction(t("Delete"), danger = true, glyph = Glyph.TRASH, run = onDelete),
                    ),
                ) { menu = false }
            }
        }
    }
    if (playing != null) LineSlider(
        playing.position.toFloat(), { actions.seek(it.toLong()) }, t("Position"), Modifier.padding(horizontal = 24.dp),
        range = 0f..clip.length.coerceAtLeast(1).toFloat(),
    )
}
