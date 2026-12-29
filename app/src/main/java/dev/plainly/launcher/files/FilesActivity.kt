package dev.plainly.launcher.files

import dev.plainly.launcher.ui.t
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Environment
import android.os.storage.StorageManager
import android.provider.Settings
import android.webkit.MimeTypeMap
import android.widget.Toast
import androidx.compose.runtime.*
import androidx.core.content.FileProvider
import dev.plainly.launcher.BuiltInActivity
import dev.plainly.launcher.ui.Ask
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.io.File

/** Lets one other app read one file, until it closes. */
private fun fileUri(context: Context, file: File): Uri = FileProvider.getUriForFile(context, "${context.packageName}.files", file)

private fun type(file: File) = MimeTypeMap.getSingleton().getMimeTypeFromExtension(file.extension.lowercase()) ?: "*/*"

/** Shows [file] in an app that can. Returns what to say if none can. */
fun openFile(context: Context, file: File): String? {
    if (file.extension.equals("apk", ignoreCase = true)) return t("Plainly can't install apps")
    return runCatching {
        context.startActivity(
            Intent(Intent.ACTION_VIEW).setDataAndType(fileUri(context, file), type(file)).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION),
        )
    }.exceptionOrNull()?.let { t("No app can open this file") }
}

class FilesActivity : BuiltInActivity() {
    private var allowed by mutableStateOf(false)

    override fun onResume() {
        super.onResume()
        allowed = Environment.isExternalStorageManager()
    }

    @Composable
    override fun Content() {
        if (!allowed) return Ask(
            t("Files needs access to all files on your phone, to show and arrange them. Nothing leaves your phone."), t("Open setting"), ::ask,
        )
        val places = remember {
            getSystemService(StorageManager::class.java).storageVolumes.mapNotNull { volume ->
                volume.directory?.let { Place(if (volume.isPrimary) t("Phone") else volume.getDescription(this), it) }
            }.ifEmpty { listOf(Place(t("Phone"), Environment.getExternalStorageDirectory())) }
        }
        FilesScreen(places, ::open, ::share, ::changed) {
            // Not finish(): that would stop a copy that is still going.
            moveTaskToBack(true)
        }
    }

    private fun ask() {
        val own = Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, Uri.fromParts("package", packageName, null))
        runCatching { startActivity(own) }.onFailure {
            runCatching { startActivity(Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION)) }
        }
    }

    private fun uri(file: File) = fileUri(this, file)

    private fun open(file: File) {
        openFile(this, file)?.let(::say)
    }

    private fun share(files: List<File>) {
        runCatching {
            val uris = files.map(::uri)
            val send = Intent(if (uris.size == 1) Intent.ACTION_SEND else Intent.ACTION_SEND_MULTIPLE)
                .setType(files.map(::type).distinct().singleOrNull() ?: "*/*").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            if (uris.size == 1) send.putExtra(Intent.EXTRA_STREAM, uris.single())
            else send.putParcelableArrayListExtra(Intent.EXTRA_STREAM, ArrayList(uris))
            send.clipData = ClipData.newRawUri(null, uris.first()).apply { uris.drop(1).forEach { addItem(ClipData.Item(it)) } }
            startActivity(Intent.createChooser(send, null))
        }.onFailure { say(t("That could not be shared")) }
    }

    /** Tells Android, so photos moved here also move in the Gallery. */
    private fun changed(files: List<File>) {
        val context = applicationContext
        CoroutineScope(Dispatchers.IO).launch {
            val paths = files.flatMap { top -> if (top.isDirectory) top.walkTopDown().filter { it.isFile }.take(5000).toList() else listOf(top) }
            if (paths.isNotEmpty()) MediaScannerConnection.scanFile(context, paths.map { it.path }.toTypedArray(), null, null)
        }
    }

    private fun say(text: String) = Toast.makeText(this, text, Toast.LENGTH_SHORT).show()
}
