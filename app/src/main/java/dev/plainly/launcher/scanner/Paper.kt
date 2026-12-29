package dev.plainly.launcher.scanner

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import androidx.compose.ui.geometry.Offset
import dev.plainly.launcher.gallery.Edits
import java.io.OutputStream
import kotlin.math.roundToInt

/** The corners of the paper in parts of the photo: top left, top right, bottom right, bottom left. */
val wholePaper = listOf(Offset(0.08f, 0.08f), Offset(0.92f, 0.08f), Offset(0.92f, 0.92f), Offset(0.08f, 0.92f))

/** Each corner keeps to its own quarter, so the paper can't turn inside out. */
fun moveCorner(corners: List<Offset>, index: Int, by: Offset): List<Offset> {
    val right = index == 1 || index == 2
    val low = index >= 2
    val to = corners[index] + by
    val at = Offset(if (right) to.x.coerceIn(0.55f, 1f) else to.x.coerceIn(0f, 0.45f), if (low) to.y.coerceIn(0.55f, 1f) else to.y.coerceIn(0f, 0.45f))
    return corners.mapIndexed { i, corner -> if (i == index) at else corner }
}

/** The paper as if seen from straight above. */
fun straighten(photo: Bitmap, corners: List<Offset>): Bitmap {
    val at = corners.map { Offset(it.x * photo.width, it.y * photo.height) }
    fun side(a: Int, b: Int, c: Int, d: Int) = maxOf((at[a] - at[b]).getDistance(), (at[c] - at[d]).getDistance()).roundToInt().coerceAtLeast(1)
    val width = side(0, 1, 3, 2)
    val height = side(0, 3, 1, 2)
    val (w, h) = width.toFloat() to height.toFloat()
    val matrix = Matrix()
    matrix.setPolyToPoly(at.flatMap { listOf(it.x, it.y) }.toFloatArray(), 0, floatArrayOf(0f, 0f, w, 0f, w, h, 0f, h), 0, 4)
    return Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).also {
        Canvas(it).drawBitmap(photo, matrix, Paint(Paint.FILTER_BITMAP_FLAG))
    }
}

/** Paper turns white and ink black. */
val blackAndWhite = Edits(light = 0.25f, contrast = 0.9f, colour = -1f)

class PdfPage(val jpeg: ByteArray, val width: Int, val height: Int)

/** One photo on each page, stored as the JPEG it is: Android's own PDF writer makes files many times larger. */
fun writePdf(out: OutputStream, pages: List<PdfPage>) {
    var at = 0
    val starts = mutableListOf<Int>()
    fun put(bytes: ByteArray) { out.write(bytes); at += bytes.size }
    fun put(text: String) = put(text.toByteArray(Charsets.ISO_8859_1))
    fun thing(head: String, body: ByteArray? = null) {
        starts += at
        put("${starts.size} 0 obj\n$head\n")
        if (body != null) { put("stream\n"); put(body); put("\nendstream\n") }
        put("endobj\n")
    }
    put("%PDF-1.4\n")
    thing("<< /Type /Catalog /Pages 2 0 R >>")
    thing("<< /Type /Pages /Count ${pages.size} /Kids [${pages.indices.joinToString(" ") { "${3 + it * 3} 0 R" }}] >>")
    pages.forEachIndexed { i, page ->
        // As wide as A4.
        val width = if (page.width > page.height) 842 else 595
        val height = (width.toFloat() * page.height / page.width).roundToInt()
        val first = 3 + i * 3
        thing(
            "<< /Type /Page /Parent 2 0 R /MediaBox [0 0 $width $height] /Contents ${first + 1} 0 R " +
                "/Resources << /XObject << /Photo ${first + 2} 0 R >> >> >>",
        )
        val draw = "$width 0 0 $height 0 0 cm /Photo Do".toByteArray()
        thing("<< /Length ${draw.size} >>", draw)
        thing(
            "<< /Type /XObject /Subtype /Image /Width ${page.width} /Height ${page.height} /ColorSpace /DeviceRGB " +
                "/BitsPerComponent 8 /Filter /DCTDecode /Length ${page.jpeg.size} >>",
            page.jpeg,
        )
    }
    val table = at
    put("xref\n0 ${starts.size + 1}\n0000000000 65535 f \n")
    starts.forEach { put(it.toString().padStart(10, '0') + " 00000 n \n") }
    put("trailer\n<< /Size ${starts.size + 1} /Root 1 0 R >>\nstartxref\n$table\n%%EOF\n")
}
