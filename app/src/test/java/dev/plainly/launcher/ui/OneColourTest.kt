package dev.plainly.launcher.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidColorFilter
import androidx.compose.ui.graphics.toArgb
import androidx.core.graphics.createBitmap
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class OneColourTest {
    private val ink = Color(0xFFF26A3D)
    private val paper = Color(0xFF1F2A26)

    private fun icon(tile: Long, drawing: Long): Bitmap = createBitmap(96, 96).also {
        val canvas = Canvas(it)
        canvas.drawColor(tile.toInt())
        canvas.drawCircle(48f, 48f, 24f, Paint().apply { color = drawing.toInt() })
    }

    private fun check(icon: Bitmap) {
        val done = createBitmap(96, 96)
        Canvas(done).drawBitmap(icon, 0f, 0f, Paint().apply { colorFilter = oneColour(icon, ink, paper).asAndroidColorFilter() })
        for ((at, wanted) in listOf(4 to paper, 48 to ink)) {
            val got = Color(done.getPixel(at, at))
            listOf(got.red - wanted.red, got.green - wanted.green, got.blue - wanted.blue).forEach { assertEquals("$at ${Integer.toHexString(got.toArgb())}", 0f, it, 0.04f) }
        }
    }

    @Test fun whiteOnGreen() = check(icon(0xFF17B667, 0xFFFFFFFF))
    @Test fun darkOnWhite() = check(icon(0xFFFFFFFF, 0xFF1A73E8))
    @Test fun whiteOnBlack() = check(icon(0xFF000000, 0xFFFFFFFF))

    @Test fun aPlainOrEmptyIconDoesNotBreak() {
        oneColour(icon(0xFF17B667, 0xFF17B667), ink, paper)
        oneColour(createBitmap(96, 96), ink, paper)
    }
}
