package dev.plainly.launcher.gallery

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import androidx.compose.ui.geometry.Offset
import kotlin.math.ceil
import kotlin.math.floor

/** Something put on a photo. Places are in parts of the picture after turning, as with the crop. */
sealed interface Mark {
    /** The same place once the picture has turned a quarter clockwise. */
    fun turned(): Mark
}

data class Drawn(val points: List<Offset>, val colour: Int) : Mark {
    override fun turned() = copy(points = points.map { it.turned() })
}

data class Written(val text: String, val at: Offset, val colour: Int) : Mark {
    override fun turned() = copy(at = at.turned())
}

/** Covered with plain black. Blurred words can sometimes be read again; these can't. */
data class Hidden(val from: Offset, val to: Offset) : Mark {
    override fun turned() = Hidden(from.turned(), to.turned())
}

private fun Offset.turned() = Offset(1 - y, x)

/** [area] is where the whole picture lies on this canvas. */
fun Canvas.draw(marks: List<Mark>, area: RectF) {
    val unit = maxOf(area.width(), area.height())
    fun x(at: Offset) = area.left + at.x * area.width()
    fun y(at: Offset) = area.top + at.y * area.height()
    marks.forEach { mark ->
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        when (mark) {
            is Drawn -> {
                paint.color = mark.colour
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = unit * 0.008f
                paint.strokeCap = Paint.Cap.ROUND
                paint.strokeJoin = Paint.Join.ROUND
                val line = Path().apply {
                    mark.points.forEachIndexed { i, at -> if (i == 0) moveTo(x(at), y(at)) else lineTo(x(at), y(at)) }
                    // A tap leaves a dot.
                    if (mark.points.size == 1) mark.points.first().let { lineTo(x(it) + 0.1f, y(it)) }
                }
                drawPath(line, paint)
            }
            is Written -> {
                paint.color = mark.colour
                paint.textSize = unit * 0.04f
                paint.isFakeBoldText = true
                drawText(mark.text, x(mark.at), y(mark.at), paint)
            }
            is Hidden -> {
                paint.color = Color.BLACK
                // Whole pixels, so nothing shines through at the edge.
                drawRect(
                    floor(minOf(x(mark.from), x(mark.to))), floor(minOf(y(mark.from), y(mark.to))),
                    ceil(maxOf(x(mark.from), x(mark.to))), ceil(maxOf(y(mark.from), y(mark.to))), paint,
                )
            }
        }
    }
}
