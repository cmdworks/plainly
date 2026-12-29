package dev.plainly.launcher.gallery

import dev.plainly.launcher.ui.MainButton
import dev.plainly.launcher.ui.Page
import dev.plainly.launcher.ui.t
import dev.plainly.launcher.ui.LineField
import dev.plainly.launcher.ui.Detail
import dev.plainly.launcher.ui.ColourDot
import dev.plainly.launcher.ui.Choice
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.gestures.detectTapGestures
import android.graphics.RectF
import dev.plainly.launcher.ui.Bar
import dev.plainly.launcher.ui.BarButton
import dev.plainly.launcher.ui.Ember
import dev.plainly.launcher.ui.Glyph
import dev.plainly.launcher.ui.LineSlider
import dev.plainly.launcher.ui.MainDot
import dev.plainly.launcher.ui.OnEmber
import androidx.compose.material3.MaterialTheme
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp

private enum class Tool(val label: String) { ADJUST("Adjust"), DRAW("Draw"), WRITE("Write"), HIDE("Hide") }

private val inks = listOf(
    t("Red") to Color(0xFFE53935), t("Yellow") to Color(0xFFFFC93C), t("Blue") to Color(0xFF2F80ED), t("White") to Color.White, t("Black") to Color.Black,
)

/** [photo] is a small version to work on; the edits are then made to the full one. */
@Composable
fun PhotoEditor(photo: ImageBitmap, busy: Boolean, onSave: (Edits) -> Unit, onClose: () -> Unit) {
    var edits by remember { mutableStateOf(Edits()) }
    var tool by remember { mutableStateOf(Tool.ADJUST) }
    var ink by remember { mutableStateOf(inks.first().second) }
    /** Where words are being put. */
    var writing by remember { mutableStateOf<Offset?>(null) }
    val adjusting = tool == Tool.ADJUST
    writing?.let { at ->
        var words by remember { mutableStateOf("") }
        BackHandler { writing = null }
        return Page(t("Write on the photo")) {
            LineField(words, t("Words"), ready = true) { words = it.take(60) }
            MainButton(t("Add"), Modifier.padding(24.dp, 20.dp), enabled = words.isNotBlank()) {
                edits = edits.copy(marks = edits.marks + Written(words.trim(), at, ink.toArgb()))
                writing = null
            }
        }
    }
    BackHandler(onBack = onClose)
    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).systemBarsPadding()) {
        CropArea(
            photo, edits, tool, ink.toArgb(), Modifier.weight(1f).fillMaxWidth(), onCrop = { edits = edits.copy(crop = it) },
            onMark = { edits = edits.copy(marks = edits.marks + it) }, onWrite = { writing = it },
        )
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp).selectableGroup()) {
            Tool.entries.forEach { one -> Choice(t(one.label), one == tool) { tool = one } }
        }
        if (tool == Tool.HIDE) Detail(t("Drag over what nobody should see. It is painted over for good in the new photo."), Modifier.padding(24.dp, 8.dp))
        if (tool == Tool.WRITE) Detail(t("Tap the photo where the words should start."), Modifier.padding(24.dp, 8.dp))
        if (tool == Tool.DRAW || tool == Tool.WRITE) Row(Modifier.padding(horizontal = 12.dp).selectableGroup()) {
            inks.forEach { (name, colour) -> ColourDot(t(name), colour, colour == ink) { ink = colour } }
        }
        if (adjusting) {
            Adjust(t("Light"), edits.light) { edits = edits.copy(light = it) }
            Adjust(t("Contrast"), edits.contrast) { edits = edits.copy(contrast = it) }
            Adjust(t("Colour"), edits.colour) { edits = edits.copy(colour = it) }
        }
        Bar(Modifier.padding(20.dp, 12.dp, 20.dp, 20.dp)) {
            BarButton(Glyph.BACK, t("Cancel"), onClick = onClose)
            BarButton(Glyph.TURN, t("Rotate")) { edits = edits.turned() }
            if (adjusting) BarButton(Glyph.UNDO, t("Reset"), enabled = edits != Edits(marks = edits.marks)) { edits = edits.onlyMarks() }
            else BarButton(Glyph.UNDO, t("Undo"), enabled = edits.marks.isNotEmpty()) { edits = edits.copy(marks = edits.marks.dropLast(1)) }
            if (busy) Text(t("Saving…"))
            MainDot(Glyph.CHECK, t("Save a copy"), enabled = !busy && edits != Edits()) { onSave(edits) }
        }
    }
}

@Composable
private fun Adjust(label: String, value: Float, onChange: (Float) -> Unit) = Row(
    Modifier.fillMaxWidth().padding(horizontal = 24.dp), verticalAlignment = Alignment.CenterVertically,
) {
    Text(label, Modifier.width(88.dp))
    LineSlider(value, onChange, label, Modifier.weight(1f), range = -1f..1f)
}

@Composable
private fun CropArea(
    photo: ImageBitmap, edits: Edits, tool: Tool, ink: Int, modifier: Modifier,
    onCrop: (Rect) -> Unit, onMark: (Mark) -> Unit, onWrite: (Offset) -> Unit,
) {
    /** The mark the finger is making. */
    var making by remember { mutableStateOf<Mark?>(null) }
    val mark by rememberUpdatedState(onMark)
    val write by rememberUpdatedState(onWrite)
    val turned = remember(photo, edits.turns) { render(photo.asAndroidBitmap(), Edits(edits.turns)).asImageBitmap() }
    val filter = remember(edits.light, edits.contrast, edits.colour) {
        ColorFilter.colorMatrix(ColorMatrix(edits.colours().array))
    }
    val crop by rememberUpdatedState(edits.crop)
    val change by rememberUpdatedState(onCrop)
    Canvas(
        modifier.padding(24.dp).semantics { contentDescription = t("Photo to crop") }.pointerInput(turned, tool, ink) {
            val area = fitted(turned, size.width.toFloat(), size.height.toFloat())
            fun part(at: Offset) = Offset(((at.x - area.left) / area.width).coerceIn(0f, 1f), ((at.y - area.top) / area.height).coerceIn(0f, 1f))
            if (tool == Tool.WRITE) return@pointerInput detectTapGestures { if (area.contains(it)) write(part(it)) }
            if (tool != Tool.ADJUST) return@pointerInput awaitEachGesture {
                val down = awaitFirstDown()
                val start = part(down.position)
                fun next(at: Offset) = (making as? Drawn)?.let { it.copy(points = it.points + at) } ?: Hidden(start, at)
                making = if (tool == Tool.DRAW) Drawn(listOf(start), ink) else null
                try {
                    if (drag(down.id) { making = next(part(it.position)); it.consume() }) making?.let(mark)
                } finally {
                    making = null
                }
            }
            awaitEachGesture {
                val down = awaitFirstDown()
                val box = crop.within(area)
                val near = listOf(
                    CropHandle.TOP_LEFT to box.topLeft, CropHandle.TOP_RIGHT to box.topRight,
                    CropHandle.BOTTOM_LEFT to box.bottomLeft, CropHandle.BOTTOM_RIGHT to box.bottomRight,
                ).minBy { (_, corner) -> (corner - down.position).getDistance() }
                val handle = when {
                    (near.second - down.position).getDistance() < 36.dp.toPx() -> near.first
                    box.contains(down.position) -> CropHandle.INSIDE
                    else -> return@awaitEachGesture
                }
                drag(down.id) {
                    val by = it.positionChange()
                    it.consume()
                    change(moveCrop(crop, handle, by.x / area.width, by.y / area.height))
                }
            }
        },
    ) {
        val area = fitted(turned, size.width, size.height)
        drawImage(
            turned, dstOffset = IntOffset(area.left.toInt(), area.top.toInt()),
            dstSize = IntSize(area.width.toInt(), area.height.toInt()), colorFilter = filter,
        )
        drawIntoCanvas {
            clipRect(area.left, area.top, area.right, area.bottom) {
                it.nativeCanvas.draw(edits.marks + listOfNotNull(making), RectF(area.left, area.top, area.right, area.bottom))
            }
        }
        if (tool != Tool.ADJUST && edits.crop == Edits().crop) return@Canvas
        val box = crop.within(area)
        val shade = OnEmber.copy(alpha = 0.6f)
        drawRect(shade, area.topLeft, Size(area.width, box.top - area.top))
        drawRect(shade, Offset(area.left, box.bottom), Size(area.width, area.bottom - box.bottom))
        drawRect(shade, Offset(area.left, box.top), Size(box.left - area.left, box.height))
        drawRect(shade, Offset(box.right, box.top), Size(area.right - box.right, box.height))
        drawRect(Color.White, box.topLeft, box.size, style = Stroke(1.5.dp.toPx()))
        if (tool == Tool.ADJUST) listOf(box.topLeft, box.topRight, box.bottomLeft, box.bottomRight).forEach { drawCircle(Ember, 9.dp.toPx(), it) }
    }
}

private fun fitted(photo: ImageBitmap, width: Float, height: Float): Rect {
    val scale = minOf(width / photo.width, height / photo.height)
    val size = Size(photo.width * scale, photo.height * scale)
    return Rect(Offset((width - size.width) / 2, (height - size.height) / 2), size)
}

private fun Rect.within(area: Rect) = Rect(
    area.left + left * area.width, area.top + top * area.height, area.left + right * area.width, area.top + bottom * area.height,
)
