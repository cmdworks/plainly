package dev.plainly.launcher.scanner

import java.time.LocalDate
import java.io.OutputStream
import java.io.File
import java.io.ByteArrayOutputStream
import kotlinx.coroutines.withContext
import kotlinx.coroutines.launch
import kotlinx.coroutines.Dispatchers
import dev.plainly.launcher.ui.t
import dev.plainly.launcher.ui.NoticeDialog
import dev.plainly.launcher.ui.Notice
import dev.plainly.launcher.ui.Choice
import dev.plainly.launcher.gallery.saveImage
import dev.plainly.launcher.gallery.render
import dev.plainly.launcher.gallery.loadPhoto
import dev.plainly.launcher.gallery.MediaItem
import dev.plainly.launcher.gallery.Edits
import androidx.lifecycle.lifecycleScope
import androidx.core.content.FileProvider
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.geometry.Offset
import androidx.compose.foundation.selection.selectableGroup
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.ImageCapture
import androidx.activity.result.contract.ActivityResultContracts
import android.os.Bundle
import android.net.Uri
import android.graphics.BitmapFactory
import android.graphics.Bitmap
import dev.plainly.launcher.ui.Bar
import dev.plainly.launcher.ui.BackButton
import dev.plainly.launcher.ui.BarButton
import dev.plainly.launcher.ui.Ember
import dev.plainly.launcher.ui.Glyph
import dev.plainly.launcher.ui.Hairline
import dev.plainly.launcher.ui.MainButton
import dev.plainly.launcher.ui.MainDot
import androidx.compose.foundation.Canvas
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import android.Manifest
import android.content.ClipData
import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.Intent
import android.os.Build
import android.os.PersistableBundle
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.view.CameraController
import androidx.camera.view.LifecycleCameraController
import androidx.camera.view.PreviewView
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.net.toUri
import androidx.lifecycle.compose.LocalLifecycleOwner
import dev.plainly.launcher.BuiltInActivity
import dev.plainly.launcher.ui.Allowed
import dev.plainly.launcher.ui.Page
import dev.plainly.launcher.ui.TextRow
import java.util.concurrent.Executors

private enum class Mode { CODE, PAPER, PAGES, MAKE }

class ScannerActivity : BuiltInActivity() {
    private var mode by mutableStateOf(Mode.CODE)
    /** Pages kept so far, until they are saved or thrown away. */
    private val scans by lazy { File(cacheDir, "scan") }
    private var pages by mutableStateOf(emptyList<File>())
    /** A photo of paper whose corners are being set. */
    private var paper by mutableStateOf<Bitmap?>(null)
    private var plain by mutableStateOf(true)
    private var busy by mutableStateOf(false)
    private var notice by mutableStateOf<Notice?>(null)

    private val saveTo = registerForActivityResult(ActivityResultContracts.CreateDocument("application/pdf")) { uri ->
        if (uri != null) work(t("The PDF could not be saved."), { pdf(contentResolver.openOutputStream(uri, "wt")!!) }) { notice = Notice(t("PDF saved.")) }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null) return clear()
        mode = Mode.valueOf(savedInstanceState.getString("mode") ?: Mode.CODE.name)
        plain = savedInstanceState.getBoolean("plain", true)
        pages = scans.listFiles().orEmpty().filter { it.name.startsWith("page") }.sortedBy { it.name }
        if (mode == Mode.PAGES && pages.isEmpty()) mode = Mode.PAPER
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString("mode", mode.name)
        outState.putBoolean("plain", plain)
    }

    private fun clear() {
        pages = emptyList()
        scans.deleteRecursively()
        File(cacheDir, "shared").deleteRecursively()
    }

    /** Runs [slow] off the main thread, then [then]; says [problem] if it fails. */
    private fun <T> work(problem: String, slow: () -> T, then: (T) -> Unit) {
        if (busy) return
        busy = true
        lifecycleScope.launch {
            val done = withContext(Dispatchers.IO) {
                try { Result.success(slow()) } catch (e: Exception) { Result.failure(e) } catch (e: OutOfMemoryError) { Result.failure(e) }
            }
            busy = false
            done.onSuccess(then).onFailure { notice = Notice(problem) }
        }
    }

    @Composable
    override fun Content() {
        var found by rememberSaveable { mutableStateOf<String?>(null) }
        val text = found
        val photo = paper
        when {
            text != null -> {
                BackHandler { found = null }
                ScanResult(text, ::openLink, ::copy, ::share) { found = null }
            }
            photo != null -> CornersPage(
                photo, busy, onTurn = { work(t("That photo could not be used."), { render(photo, Edits(turns = 1)) }) { paper = it } },
                onKeep = { corners -> keep(photo, corners) },
            ) { paper = null }
            mode == Mode.MAKE -> MakeCodePage(::shareCode, { code ->
                work(t("The code could not be saved."), { saveImage(applicationContext, "Code", code)!! }) { notice = Notice(t("Saved to your photos.")) }
            }) { mode = Mode.CODE }
            mode == Mode.PAGES -> PagesPage(
                pages, plain, busy, onPlain = { plain = it },
                onRemove = { page -> page.delete(); pages = pages - page; if (pages.isEmpty()) mode = Mode.PAPER },
                onAdd = { mode = Mode.PAPER }, onShare = ::sharePdf, onSave = { saveTo.launch("Scan ${LocalDate.now()}.pdf") },
            ) { notice = Notice(t("Throw these pages away?"), t("Delete pages"), other = t("Cancel")) { clear(); mode = Mode.CODE } }
            else -> {
                if (mode == Mode.PAPER) BackHandler { mode = if (pages.isEmpty()) Mode.CODE else Mode.PAGES }
                Allowed(
                    Manifest.permission.CAMERA, t("Scanner needs the camera to see codes and paper. Everything stays on your phone, and nothing is kept unless you save it."),
                ) { Camera { found = it } }
            }
        }
        notice?.let { NoticeDialog(it) { notice = null } }
    }

    private fun keep(photo: Bitmap, corners: List<Offset>) = work(t("That photo could not be used."), {
        scans.mkdirs()
        File(scans, "page${System.currentTimeMillis()}.jpg").also { file ->
            file.outputStream().use { check(straighten(photo, corners).compress(Bitmap.CompressFormat.JPEG, 85, it)) }
        }
    }) { page -> pages = pages + page; paper = null; mode = Mode.PAGES }

    private fun pdf(to: OutputStream) = to.buffered().use { out ->
        val bare = plain
        writePdf(out, pages.map { file ->
            val size = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(file.path, size)
            val bytes = if (!bare) file.readBytes() else ByteArrayOutputStream().also {
                check(render(BitmapFactory.decodeFile(file.path), blackAndWhite).compress(Bitmap.CompressFormat.JPEG, 80, it))
            }.toByteArray()
            PdfPage(bytes, size.outWidth, size.outHeight)
        })
    }

    private fun sharePdf() = shareFile("Scan ${LocalDate.now()}.pdf", "application/pdf") { pdf(it.outputStream()) }

    private fun shareCode(code: Bitmap) = shareFile("Code.png", "image/png") { file ->
        file.outputStream().use { check(code.compress(Bitmap.CompressFormat.PNG, 100, it)) }
    }

    private fun shareFile(name: String, type: String, write: (File) -> Unit) = work(t("That could not be shared."), {
        val file = File(File(cacheDir, "shared").apply { mkdirs() }, name)
        write(file)
        FileProvider.getUriForFile(this, "$packageName.files", file)
    }) { uri ->
        val send = Intent(Intent.ACTION_SEND).setType(type).putExtra(Intent.EXTRA_STREAM, uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        send.clipData = ClipData.newRawUri(null, uri)
        runCatching { startActivity(Intent.createChooser(send, null)) }
    }

    /** Takes a photo of the paper and opens it to set the corners. */
    private fun shoot(controller: LifecycleCameraController) {
        if (busy) return
        busy = true
        val file = File(scans.apply { mkdirs() }, "photo.jpg")
        fun failed() { busy = false; notice = Notice(t("The photo could not be taken.")) }
        runCatching {
            controller.takePicture(
                ImageCapture.OutputFileOptions.Builder(file).build(), mainExecutor,
                object : ImageCapture.OnImageSavedCallback {
                    override fun onImageSaved(result: ImageCapture.OutputFileResults) {
                        busy = false
                        work(t("The photo could not be taken."), {
                            // Sharp enough for small print, and small enough for any phone's memory.
                            loadPhoto(applicationContext, MediaItem(0, 0, "", false, from = Uri.fromFile(file).toString()), 2400, editable = true)!!
                                .asAndroidBitmap().also { file.delete() }
                        }) { paper = it }
                    }

                    override fun onError(problem: ImageCaptureException) = failed()
                },
            )
        }.onFailure { failed() }
    }

    @Composable
    private fun Camera(onFound: (String) -> Unit) {
        val owner = LocalLifecycleOwner.current
        var torch by remember { mutableStateOf(false) }
        val found by rememberUpdatedState(onFound)
        val controller = remember { LifecycleCameraController(this) }
        val paper = mode == Mode.PAPER
        DisposableEffect(owner, paper) {
            controller.setEnabledUseCases(if (paper) CameraController.IMAGE_CAPTURE else CameraController.IMAGE_ANALYSIS)
            val worker = Executors.newSingleThreadExecutor()
            val reader = CodeReader()
            var done = false
            controller.cameraSelector = CameraSelector.DEFAULT_BACK_CAMERA
            controller.imageAnalysisBackpressureStrategy = ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST
            if (!paper) controller.setImageAnalysisAnalyzer(worker) { image ->
                val text = image.use {
                    val plane = it.planes[0]
                    // The last row may stop short of its full stride.
                    val light = ByteArray(plane.rowStride * it.height)
                    plane.buffer.get(light, 0, minOf(light.size, plane.buffer.remaining()))
                    runCatching { reader.read(light, it.width, it.height, plane.rowStride) }.getOrNull()
                }
                if (!text.isNullOrEmpty()) runOnUiThread { if (!done) { done = true; found(text) } }
            }
            controller.bindToLifecycle(owner)
            onDispose {
                done = true
                controller.clearImageAnalysisAnalyzer()
                controller.unbind()
                worker.shutdown()
            }
        }
        Box(Modifier.fillMaxSize().background(Color.Black), contentAlignment = Alignment.Center) {
            AndroidView({ PreviewView(it).apply { this.controller = controller } }, Modifier.fillMaxSize())
            if (!paper) Canvas(Modifier.size(260.dp)) {
                // Four corners around where the code goes.
                val long = 38.dp.toPx()
                val round = 14.dp.toPx()
                repeat(4) { turn ->
                    rotate(turn * 90f) {
                        val corner = Path().apply { moveTo(0f, long); lineTo(0f, round); quadraticTo(0f, 0f, round, 0f); lineTo(long, 0f) }
                        drawPath(corner, Ember, style = Stroke(3.dp.toPx(), cap = StrokeCap.Round))
                    }
                }
            }
            Bar(Modifier.align(Alignment.BottomCenter).systemBarsPadding().padding(20.dp)) {
                BackButton()
                Row(Modifier.selectableGroup()) {
                    Choice(t("Code"), !paper) { mode = Mode.CODE }
                    Choice(t("Paper"), paper) { mode = Mode.PAPER }
                }
                BarButton(Glyph.LIGHT, if (torch) t("Light off") else t("Light"), on = torch) {
                    torch = !torch
                    controller.enableTorch(torch)
                }
                if (paper) MainDot(Glyph.PHOTO, t("Take a photo of the paper"), enabled = !busy) { shoot(controller) }
                else BarButton(Glyph.PLUS, t("Make a code")) { mode = Mode.MAKE }
            }
        }
    }

    private fun openLink(address: String) {
        runCatching {
            startActivity(Intent(Intent.ACTION_VIEW, address.toUri().normalizeScheme()).addCategory(Intent.CATEGORY_BROWSABLE))
        }.onFailure { Toast.makeText(this, t("No app can open this link"), Toast.LENGTH_SHORT).show() }
    }

    private fun copy(text: String) {
        val clip = ClipData.newPlainText("Code", text)
        // Keeps a Wi-Fi password out of Android's "copied" preview.
        if (Build.VERSION.SDK_INT >= 33) clip.description.extras =
            PersistableBundle().apply { putBoolean(ClipDescription.EXTRA_IS_SENSITIVE, scanned(text) !is Scanned.Link) }
        getSystemService(ClipboardManager::class.java).setPrimaryClip(clip)
        if (Build.VERSION.SDK_INT < 33) Toast.makeText(this, t("Copied"), Toast.LENGTH_SHORT).show()
    }

    private fun share(text: String) {
        runCatching {
            startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text), null))
        }
    }
}

/** What the code says, in full, before anything can be done with it. */
@Composable
fun ScanResult(text: String, onOpen: (String) -> Unit, onCopy: (String) -> Unit, onShare: (String) -> Unit, onAgain: () -> Unit) {
    val code = remember(text) { scanned(text) }
    val name = if (code is Scanned.Link) t("Link") else if (code is Scanned.Wifi) "Wi-Fi" else t("Text")
    Page(
        (code as? Scanned.Wifi)?.name ?: name, if (code is Scanned.Wifi) t("Wi-Fi network") else null,
        bar = { Bar { BackButton(); Text(t("Scan another")); MainDot(Glyph.SCANNER, t("Scan another"), onClick = onAgain) } },
    ) {
        SelectionContainer(Modifier.heightIn(max = 320.dp).verticalScroll(rememberScrollState()).padding(24.dp, 0.dp, 24.dp, 20.dp)) {
            Text(if (code is Scanned.Wifi) t("Password: %s", code.password ?: t("none")) else text, fontSize = 18.sp, lineHeight = 26.sp)
        }
        when (code) {
            is Scanned.Link -> {
                MainButton(t("Open link"), Modifier.padding(horizontal = 24.dp)) { onOpen(code.address) }
                Hairline()
                TextRow(t("Copy")) { onCopy(text) }
            }
            is Scanned.Wifi -> code.password?.let { MainButton(t("Copy password"), Modifier.padding(24.dp, 0.dp, 24.dp, 12.dp)) { onCopy(it) } }
            is Scanned.Text -> MainButton(t("Copy"), Modifier.padding(24.dp, 0.dp, 24.dp, 12.dp)) { onCopy(text) }
        }
        TextRow(t("Share")) { onShare(text) }
    }
}
