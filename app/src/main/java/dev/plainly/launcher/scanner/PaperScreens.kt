package dev.plainly.launcher.scanner

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import dev.plainly.launcher.ui.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/** The person drags the dots to the corners of the paper. */
@Composable
fun CornersPage(photo: Bitmap, busy: Boolean, onTurn: () -> Unit, onKeep: (List<Offset>) -> Unit, onBack: () -> Unit) {
    var corners by remember(photo) { mutableStateOf(wholePaper) }
    val image = remember(photo) { photo.asImageBitmap() }
    BackHandler(onBack = onBack)
    fun area(width: Float, height: Float): Rect {
        val scale = minOf(width / image.width, height / image.height)
        val size = Size(image.width * scale, image.height * scale)
        return Rect(Offset((width - size.width) / 2, (height - size.height) / 2), size)
    }
    fun Offset.within(area: Rect) = Offset(area.left + x * area.width, area.top + y * area.height)
    val line = MaterialTheme.colorScheme.primary
    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).systemBarsPadding()) {
        Canvas(
            Modifier.weight(1f).fillMaxWidth().padding(28.dp).semantics { contentDescription = t("Photo of the paper") }.pointerInput(photo) {
                val area = area(size.width.toFloat(), size.height.toFloat())
                awaitEachGesture {
                    val down = awaitFirstDown()
                    val near = corners.indices.minBy { (corners[it].within(area) - down.position).getDistance() }
                    drag(down.id) {
                        val by = it.positionChange()
                        it.consume()
                        corners = moveCorner(corners, near, Offset(by.x / area.width, by.y / area.height))
                    }
                }
            },
        ) {
            val area = area(size.width, size.height)
            drawImage(image, dstOffset = IntOffset(area.left.toInt(), area.top.toInt()), dstSize = IntSize(area.width.toInt(), area.height.toInt()))
            val at = corners.map { it.within(area) }
            at.indices.forEach { drawLine(line, at[it], at[(it + 1) % 4], 2.dp.toPx()) }
            at.forEach { drawCircle(Ember, 11.dp.toPx(), it) }
        }
        Detail(t("Drag the dots to the corners of the paper."), Modifier.padding(24.dp, 4.dp))
        Bar(Modifier.padding(20.dp, 12.dp, 20.dp, 20.dp)) {
            BarButton(Glyph.BACK, t("Back"), onClick = onBack)
            BarButton(Glyph.TURN, t("Rotate"), enabled = !busy, onClick = onTurn)
            MainDot(Glyph.CHECK, t("Keep this page"), enabled = !busy) { onKeep(corners) }
        }
    }
}

@Composable
fun PagesPage(
    pages: List<File>, plain: Boolean, busy: Boolean, onPlain: (Boolean) -> Unit, onRemove: (File) -> Unit,
    onAdd: () -> Unit, onShare: () -> Unit, onSave: () -> Unit, onBack: () -> Unit,
) {
    BackHandler(onBack = onBack)
    Page(
        t("Scan"), if (pages.size == 1) t("1 page") else t("%d pages", pages.size),
        bar = {
            Bar {
                BarButton(Glyph.BACK, t("Back"), onClick = onBack)
                BarButton(Glyph.PLUS, t("Add a page"), enabled = !busy, onClick = onAdd)
                BarButton(Glyph.SHARE, t("Share"), enabled = !busy, onClick = onShare)
                MainDot(Glyph.CHECK, t("Save as PDF"), enabled = !busy, onClick = onSave)
            }
        },
    ) {
        FlowRow(Modifier.padding(horizontal = 12.dp).selectableGroup()) {
            Choice(t("Black and white"), plain) { onPlain(true) }
            Choice(t("In colour"), !plain) { onPlain(false) }
        }
        pages.withIndex().chunked(2).forEach { row ->
            Row(Modifier.padding(horizontal = 18.dp, vertical = 6.dp)) {
                row.forEach { (index, file) -> PagePicture(file, index + 1, plain, Modifier.weight(1f)) { onRemove(file) } }
                if (row.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun PagePicture(file: File, number: Int, plain: Boolean, modifier: Modifier, onRemove: () -> Unit) {
    var menu by remember { mutableStateOf(false) }
    val image by produceState<ImageBitmap?>(null, file) {
        value = withContext(Dispatchers.IO) { BitmapFactory.decodeFile(file.path, BitmapFactory.Options().apply { inSampleSize = 4 })?.asImageBitmap() }
    }
    Column(modifier.padding(6.dp).clickable(onClickLabel = t("Page options")) { menu = true }, horizontalAlignment = Alignment.CenterHorizontally) {
        image?.let {
            Image(
                it, null, Modifier.fillMaxWidth(), contentScale = ContentScale.FillWidth,
                colorFilter = if (plain) ColorFilter.colorMatrix(ColorMatrix(blackAndWhite.colours().array)) else null,
            )
        } ?: Box(Modifier.fillMaxWidth().aspectRatio(0.7f).background(MaterialTheme.colorScheme.outlineVariant))
        Text(t("Page %d", number), Modifier.padding(top = 6.dp))
        AppMenu(menu, listOf(MenuAction(t("Remove page"), danger = true, glyph = Glyph.TRASH, run = onRemove))) { menu = false }
    }
}
