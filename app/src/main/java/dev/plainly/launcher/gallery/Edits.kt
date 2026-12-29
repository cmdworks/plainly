package dev.plainly.launcher.gallery

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RectF
import androidx.compose.ui.geometry.Rect
import kotlin.math.roundToInt

private val WHOLE = Rect(0f, 0f, 1f, 1f)
const val MIN_CROP = 0.1f

/** What to do to a photo. [crop] is in parts of the picture after turning; the rest go from -1 to 1. */
data class Edits(
    val turns: Int = 0, val crop: Rect = WHOLE,
    val light: Float = 0f, val contrast: Float = 0f, val colour: Float = 0f,
    val marks: List<Mark> = emptyList(),
) {
    /** A quarter turn clockwise. */
    fun turned() = copy(turns = (turns + 1) % 4, crop = Rect(1 - crop.bottom, crop.left, 1 - crop.top, crop.right), marks = marks.map { it.turned() })

    /** Only the marks are left, on the picture as it was. */
    fun onlyMarks(): Edits = if (turns != 0) turned().onlyMarks() else Edits(marks = marks)

    fun colours() = ColorMatrix().apply {
        setSaturation(1 + colour)
        val scale = 1 + contrast * 0.7f
        val shift = 127.5f * (1 - scale) + light * 110
        postConcat(
            ColorMatrix(floatArrayOf(scale, 0f, 0f, 0f, shift, 0f, scale, 0f, 0f, shift, 0f, 0f, scale, 0f, shift, 0f, 0f, 0f, 1f, 0f)),
        )
    }
}

fun render(source: Bitmap, edits: Edits): Bitmap {
    val turn = Matrix().apply { postRotate(90f * edits.turns) }
    val bounds = RectF(0f, 0f, source.width.toFloat(), source.height.toFloat()).also { turn.mapRect(it) }
    val left = (edits.crop.left * bounds.width()).roundToInt()
    val top = (edits.crop.top * bounds.height()).roundToInt()
    val width = ((edits.crop.right * bounds.width()).roundToInt() - left).coerceAtLeast(1)
    val height = ((edits.crop.bottom * bounds.height()).roundToInt() - top).coerceAtLeast(1)
    turn.postTranslate(-bounds.left - left, -bounds.top - top)
    val out = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
    val paint = Paint(Paint.FILTER_BITMAP_FLAG).apply { colorFilter = ColorMatrixColorFilter(edits.colours()) }
    Canvas(out).apply {
        // A JPEG has no see-through parts; they would turn black.
        drawColor(Color.WHITE)
        drawBitmap(source, turn, paint)
        draw(edits.marks, RectF(-left.toFloat(), -top.toFloat(), bounds.width() - left, bounds.height() - top))
    }
    return out
}

enum class CropHandle { TOP_LEFT, TOP_RIGHT, BOTTOM_LEFT, BOTTOM_RIGHT, INSIDE }

fun moveCrop(crop: Rect, handle: CropHandle, dx: Float, dy: Float): Rect {
    if (handle == CropHandle.INSIDE) {
        return crop.translate(dx.coerceIn(-crop.left, 1 - crop.right), dy.coerceIn(-crop.top, 1 - crop.bottom))
    }
    val onLeft = handle == CropHandle.TOP_LEFT || handle == CropHandle.BOTTOM_LEFT
    val onTop = handle == CropHandle.TOP_LEFT || handle == CropHandle.TOP_RIGHT
    return Rect(
        left = if (onLeft) (crop.left + dx).coerceIn(0f, crop.right - MIN_CROP) else crop.left,
        top = if (onTop) (crop.top + dy).coerceIn(0f, crop.bottom - MIN_CROP) else crop.top,
        right = if (onLeft) crop.right else (crop.right + dx).coerceIn(crop.left + MIN_CROP, 1f),
        bottom = if (onTop) crop.bottom else (crop.bottom + dy).coerceIn(crop.top + MIN_CROP, 1f),
    )
}
