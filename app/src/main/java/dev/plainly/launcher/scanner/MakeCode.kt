package dev.plainly.launcher.scanner

import android.graphics.Bitmap
import android.graphics.Color
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.unit.dp
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import dev.plainly.launcher.ui.*

/** A QR code with [text] in it, or null if it is too long for one. */
fun makeCode(text: String): Bitmap? = runCatching {
    // Said only when needed: some simple scanners stumble over it.
    val hints = if (text.all { it.code < 128 }) emptyMap() else mapOf(EncodeHintType.CHARACTER_SET to "UTF-8")
    val dots = QRCodeWriter().encode(text, BarcodeFormat.QR_CODE, 0, 0, hints)
    val scale = (1024 / dots.width).coerceAtLeast(2)
    val side = dots.width * scale
    val pixels = IntArray(side * side) { if (dots.get(it % side / scale, it / side / scale)) Color.BLACK else Color.WHITE }
    Bitmap.createBitmap(pixels, side, side, Bitmap.Config.ARGB_8888)
}.getOrNull()

/** What phones understand as a Wi-Fi network. */
fun wifiCode(name: String, password: String): String {
    fun safe(text: String) = text.replace(Regex("""([\\;,:"])"""), """\\$1""")
    return if (password.isEmpty()) "WIFI:T:nopass;S:${safe(name)};;" else "WIFI:T:WPA;S:${safe(name)};P:${safe(password)};;"
}

@Composable
fun MakeCodePage(onShare: (Bitmap) -> Unit, onSave: (Bitmap) -> Unit, onBack: () -> Unit) {
    var wifi by rememberSaveable { mutableStateOf(false) }
    var text by rememberSaveable { mutableStateOf("") }
    var name by rememberSaveable { mutableStateOf("") }
    var password by rememberSaveable { mutableStateOf("") }
    val inside = if (!wifi) text.trim() else if (name.isBlank()) "" else wifiCode(name.trim(), password)
    val code = remember(inside) { if (inside.isEmpty()) null else makeCode(inside) }
    BackHandler(onBack = onBack)
    Page(
        t("Make a code"),
        bar = {
            Bar {
                BarButton(Glyph.BACK, t("Back"), onClick = onBack)
                BarText(t("Save to photos"), enabled = code != null) { code?.let(onSave) }
                MainDot(Glyph.SHARE, t("Share"), enabled = code != null) { code?.let(onShare) }
            }
        },
    ) {
        FlowRow(Modifier.padding(horizontal = 12.dp).selectableGroup()) {
            Choice(t("Text or link"), !wifi) { wifi = false }
            Choice("Wi-Fi", wifi) { wifi = true }
        }
        if (!wifi) LineField(text, t("Text or link")) { text = it }
        else {
            LineField(name, t("Network name")) { name = it }
            LineField(password, t("Password")) { password = it }
        }
        if (inside.isNotEmpty() && code == null) Detail(t("That is too long for a code."), Modifier.padding(24.dp))
        if (wifi && code != null) Detail(t("Anyone who scans this can join and read the password."), Modifier.padding(24.dp, 16.dp, 24.dp, 0.dp))
        code?.let {
            Box(Modifier.fillMaxWidth().padding(24.dp), Alignment.Center) {
                Image(
                    it.asImageBitmap(), t("The code"), filterQuality = FilterQuality.None,
                    modifier = Modifier.widthIn(max = 280.dp).aspectRatio(1f).background(androidx.compose.ui.graphics.Color.White, RoundedCornerShape(20.dp)).padding(8.dp),
                )
            }
        }
    }
}
