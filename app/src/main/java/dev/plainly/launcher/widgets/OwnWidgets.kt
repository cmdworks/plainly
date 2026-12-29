package dev.plainly.launcher.widgets

import androidx.compose.foundation.text.TextAutoSize
import dev.plainly.launcher.ui.t
import android.content.Context
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.net.Uri
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import dev.plainly.launcher.notes.Note
import dev.plainly.launcher.ui.Detail
import dev.plainly.launcher.ui.LineProgress
import dev.plainly.launcher.ui.NumberText
import dev.plainly.launcher.ui.soft
import java.io.File

private const val PHOTO_SIDE = 1200

private val TileShape = RoundedCornerShape(28.dp, 28.dp, 10.dp, 28.dp)

/** The tile the clock, battery and photo sit on. */
@Composable
private fun Tile(label: String, modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) = Column(
    Modifier.fillMaxSize().soft(TileShape).clip(TileShape).background(MaterialTheme.colorScheme.surface)
        .semantics { contentDescription = label }.then(modifier).padding(horizontal = 18.dp),
    verticalArrangement = Arrangement.Center, content = content,
)

@Composable
fun ClockWidget(time: String, date: String) = Tile(t("Clock widget")) {
    Detail(date, maxLines = 1)
    Text(time, style = NumberText.copy(fontSize = 52.sp, lineHeight = 54.sp, letterSpacing = (-0.05).em), maxLines = 1, softWrap = false, color = MaterialTheme.colorScheme.onSurface, autoSize = TextAutoSize.StepBased(20.sp, 52.sp))
}

/** Up to three cities and their time. */
@Composable
fun WorldWidget(cities: List<Pair<String, String>>) = Tile(t("World clock widget")) {
    if (cities.isEmpty()) Text(t("Add cities in Clock"), color = MaterialTheme.colorScheme.onSurfaceVariant)
    cities.forEach { (name, time) ->
        Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
            Detail(name, Modifier.weight(1f).padding(end = 8.dp), maxLines = 1)
            Text(time, style = NumberText.copy(fontSize = 20.sp, lineHeight = 24.sp), maxLines = 1, softWrap = false, color = MaterialTheme.colorScheme.onSurface)
        }
    }
}

@Composable
fun BatteryWidget(percent: Int, charging: Boolean) = Tile(t("Battery widget")) {
    Detail(if (charging) t("Charging") else t("Battery"), maxLines = 1)
    Text("$percent%", maxLines = 1, softWrap = false, style = NumberText.copy(fontSize = 40.sp, lineHeight = 44.sp, letterSpacing = (-0.04).em), color = MaterialTheme.colorScheme.onSurface, autoSize = TextAutoSize.StepBased(20.sp, 40.sp))
    LineProgress(percent / 100f, Modifier.padding(top = 4.dp), dot = 14.dp)
}

/** The pinned note, or the last one written. Null when there is none to show. */
@Composable
fun NoteWidget(note: Note?, onOpen: () -> Unit) = Tile(t("Note widget"), Modifier.clickable(onClick = onOpen)) {
    if (note == null) return@Tile Text(t("No note to show"), color = MaterialTheme.colorScheme.onSurfaceVariant)
    Text(note.title, color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
    val rest = note.text.trimStart().substringAfter('\n', "").trim()
    if (rest.isNotEmpty()) Detail(rest, Modifier.padding(top = 4.dp), maxLines = 5)
}

/** [time] is null when no alarm is set on the phone, by any app. */
@Composable
fun AlarmWidget(time: String?, until: String?, onOpen: () -> Unit) = Tile(t("Next alarm widget"), Modifier.clickable(onClick = onOpen)) {
    Detail(t("Next alarm"), maxLines = 1)
    Text(time ?: t("None"), style = NumberText.copy(fontSize = 40.sp, lineHeight = 44.sp, letterSpacing = (-0.04).em), maxLines = 1, softWrap = false, color = MaterialTheme.colorScheme.onSurface, autoSize = TextAutoSize.StepBased(20.sp, 40.sp))
    if (until != null) Detail(until, maxLines = 1)
}

/** Today's events as time and title. [hint] says what to do when they can't be shown. */
@Composable
fun CalendarWidget(events: List<Pair<String, String>>, hint: String?, onOpen: () -> Unit) = Tile(t("Today's events widget"), Modifier.clickable(onClick = onOpen)) {
    Detail(t("Today"), maxLines = 1)
    if (hint != null || events.isEmpty()) Text(hint ?: t("Nothing more today"), color = MaterialTheme.colorScheme.onSurfaceVariant)
    events.take(3).forEach { (time, title) ->
        Text(title, Modifier.padding(top = 4.dp), color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Medium, fontSize = 15.sp, lineHeight = 18.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Detail(time, maxLines = 1)
    }
}

/** [version] changes when a new photo has been saved. */
@Composable
fun PhotoWidget(file: File, version: Int, onChoose: () -> Unit) {
    val photo by produceState<android.graphics.Bitmap?>(null, file, version) {
        value = withContext(Dispatchers.IO) { if (file.exists()) android.graphics.BitmapFactory.decodeFile(file.path) else null }
    }
    val bitmap = photo
    if (bitmap == null) Tile(t("Photo widget"), Modifier.clickable(onClick = onChoose)) {
        Text(t("Choose a photo"), color = MaterialTheme.colorScheme.onSurfaceVariant)
    } else Image(
        bitmap.asImageBitmap(), contentDescription = t("Photo widget"), contentScale = ContentScale.Crop,
        modifier = Modifier.fillMaxSize().clip(TileShape),
    )
}

fun photoFile(context: Context, key: String) = File(context.filesDir, "photo-${key.substringAfter(':')}.jpg")

/** A small private copy, so the widget keeps working if the original moves. */
fun savePhoto(context: Context, from: Uri, to: File, side: Int = PHOTO_SIDE): Boolean = runCatching {
    val source = ImageDecoder.createSource(context.contentResolver, from)
    val bitmap = ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
        decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
        val longest = maxOf(info.size.width, info.size.height)
        if (longest > side) decoder.setTargetSize(
            (info.size.width * side / longest).coerceAtLeast(1), (info.size.height * side / longest).coerceAtLeast(1),
        )
    }
    to.outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, 88, it) }
}.getOrDefault(false)
