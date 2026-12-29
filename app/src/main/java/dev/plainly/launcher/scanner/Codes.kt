package dev.plainly.launcher.scanner

import com.google.zxing.BarcodeFormat
import com.google.zxing.BinaryBitmap
import com.google.zxing.DecodeHintType
import com.google.zxing.MultiFormatReader
import com.google.zxing.PlanarYUVLuminanceSource
import com.google.zxing.ReaderException
import com.google.zxing.common.HybridBinarizer

/** Finds a QR code or barcode in a camera picture. Use one from one thread only. */
class CodeReader {
    private val reader = MultiFormatReader().apply {
        setHints(
            mapOf(
                DecodeHintType.TRY_HARDER to true,
                DecodeHintType.POSSIBLE_FORMATS to listOf(
                    BarcodeFormat.QR_CODE, BarcodeFormat.DATA_MATRIX, BarcodeFormat.AZTEC, BarcodeFormat.PDF_417,
                    BarcodeFormat.EAN_13, BarcodeFormat.EAN_8, BarcodeFormat.UPC_A, BarcodeFormat.UPC_E,
                    BarcodeFormat.CODE_128, BarcodeFormat.CODE_39, BarcodeFormat.ITF,
                ),
            ),
        )
    }

    /** [light] is brightness, one byte a pixel, with [stride] bytes to a row. */
    fun read(light: ByteArray, width: Int, height: Int, stride: Int): String? =
        decode(light, width, height, stride) ?: run {
            // Striped barcodes only read along the row, and the camera's rows usually run down the phone.
            val turned = ByteArray(width * height)
            for (y in 0 until height) for (x in 0 until width) turned[x * height + height - 1 - y] = light[y * stride + x]
            decode(turned, height, width, height)
        }

    private fun decode(light: ByteArray, width: Int, height: Int, stride: Int): String? = try {
        val source = PlanarYUVLuminanceSource(light, stride, height, 0, 0, width, height, false)
        reader.decodeWithState(BinaryBitmap(HybridBinarizer(source))).text
    } catch (e: ReaderException) {
        null
    } finally {
        reader.reset()
    }
}

sealed interface Scanned {
    data class Link(val address: String) : Scanned
    data class Wifi(val name: String, val password: String?) : Scanned
    data class Text(val text: String) : Scanned
}

/** Only web addresses count as links: other kinds could make some other app do something. */
fun scanned(text: String): Scanned {
    if (Regex("https?://\\S+", RegexOption.IGNORE_CASE).matches(text)) return Scanned.Link(text)
    if (text.startsWith("WIFI:", ignoreCase = true)) {
        // Fields end at a ";" that has no backslash before it.
        val fields = Regex("([A-Z]+):((?:\\\\.|[^;\\\\])*);").findAll(text.drop(5))
            .associate { it.groupValues[1] to it.groupValues[2].replace(Regex("\\\\(.)"), "$1") }
        val name = fields["S"]
        if (!name.isNullOrEmpty()) return Scanned.Wifi(name, fields["P"]?.takeIf { it.isNotEmpty() })
    }
    return Scanned.Text(text)
}
