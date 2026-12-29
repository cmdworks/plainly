package dev.plainly.launcher.gallery

import dev.plainly.launcher.ui.t
import android.Manifest
import android.app.PendingIntent
import android.content.ClipData
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import dev.plainly.launcher.ui.Notice
import dev.plainly.launcher.ui.NoticeDialog
import android.provider.MediaStore
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.*
import dev.plainly.launcher.BuiltInActivity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class GalleryActivity : BuiltInActivity() {
    private var access by mutableStateOf(Access.NONE)
    /** Bumped whenever the photos may have changed: on return, after a change. */
    private var version by mutableIntStateOf(0)

    private val permissionRequest =
        registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { results ->
            refresh()
            // Android stops showing the dialog after two refusals; App info is the only way then.
            if (access == Access.NONE && results.isNotEmpty() &&
                wanted().none(::shouldShowRequestPermissionRationale)
            ) openAppInfo()
        }

    /** What to move, and where, once Android has asked. Saved, as the screen may be rebuilt meanwhile. */
    private var waiting = emptyList<MediaItem>()
    private var into = ""
    /** Chosen beyond what Android moves at once. */
    private var left = 0

    private val moveRequest = registerForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { result ->
        val items = waiting
        val folder = into
        val more = left
        waiting = emptyList()
        if (result.resultCode == RESULT_OK) {
            val context = applicationContext
            work(t("Moving"), "moved", items.size) { moveTo(context, items, folder) + more }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val ids = savedInstanceState?.getLongArray("ids") ?: return
        val videos = savedInstanceState.getBooleanArray("videos") ?: return
        waiting = ids.mapIndexed { i, id -> MediaItem(id, 0, "", videos[i]) }
        into = savedInstanceState.getString("folder").orEmpty()
        left = savedInstanceState.getInt("left")
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putLongArray("ids", waiting.map { it.id }.toLongArray())
        outState.putBooleanArray("videos", waiting.map { it.video }.toBooleanArray())
        outState.putString("folder", into)
        outState.putInt("left", left)
    }

    private fun busy() = FileJobs.doing?.let { FileJobs.failed = t("Still busy. Try again when it's done."); true } ?: false

    private fun move(items: List<MediaItem>, folder: String) {
        if (busy()) return
        // Android takes at most 2,000 at a time.
        val some = items.take(2000)
        val intent = runCatching { MediaStore.createWriteRequest(contentResolver, some.map { it.uri() }) }.getOrNull()
        if (intent == null) {
            FileJobs.failed = t("Android didn't allow these to be moved.")
            return
        }
        waiting = some
        into = folder
        left = items.size - some.size
        moveRequest.launch(IntentSenderRequest.Builder(intent.intentSender).build())
    }

    private fun copy(items: List<MediaItem>, folder: String) {
        if (busy()) return
        val context = applicationContext
        work(t("Copying"), "copied", items.size) { copyTo(context, items, folder) }
    }

    private fun work(doing: String, done: String, count: Int, run: () -> Int) {
        FileJobs.start("$doing $count ${if (count == 1) "item" else "items"}…", done, run)
    }

    private val changeRequest =
        registerForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { version++ }

    private fun wanted(): Array<String> = when {
        Build.VERSION.SDK_INT >= 34 -> arrayOf(
            Manifest.permission.READ_MEDIA_IMAGES, Manifest.permission.READ_MEDIA_VIDEO,
            Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED,
        )
        Build.VERSION.SDK_INT >= 33 ->
            arrayOf(Manifest.permission.READ_MEDIA_IMAGES, Manifest.permission.READ_MEDIA_VIDEO)
        else -> arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE)
    }

    private fun granted(permission: String) = checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED

    private fun refresh() {
        access = access(
            all = wanted().filter { it != Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED }.all(::granted),
            selected = Build.VERSION.SDK_INT >= 34 && granted(Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED),
        )
        version++
    }

    override fun onResume() {
        super.onResume()
        refresh()
    }

    @Composable
    override fun Content() {
        val shown = intent.data?.takeIf { intent.action == Intent.ACTION_VIEW }
        if (shown != null) {
            val item = remember {
                val type = intent.type ?: contentResolver.getType(shown).orEmpty()
                MediaItem(0, 0, "", type.startsWith("video/"), from = shown.toString())
            }
            return Opened(item) { play(item) }
        }
        val items by produceState<List<MediaItem>?>(null, access, version, FileJobs.finished) {
            if (access != Access.NONE) value = withContext(Dispatchers.IO) { loadMedia(applicationContext) }
        }
        GalleryScreen(
            access = access,
            items = items,
            onAsk = { permissionRequest.launch(wanted()) },
            actions = actions,
        )
        var hidden by remember { mutableStateOf<String?>(null) }
        val doing = FileJobs.doing
        if (doing != null && doing != hidden) NoticeDialog(Notice(doing)) { hidden = doing }
        FileJobs.failed?.let { NoticeDialog(Notice(it)) { FileJobs.failed = null } }
    }

    private val actions = GalleryActions(
        share = ::share,
        trash = { ask(it) { uris -> MediaStore.createTrashRequest(contentResolver, uris, true) } },
        restore = { ask(it) { uris -> MediaStore.createTrashRequest(contentResolver, uris, false) } },
        deleteForever = { ask(it) { uris -> MediaStore.createDeleteRequest(contentResolver, uris) } },
        favourite = { items, on -> ask(items) { uris -> MediaStore.createFavoriteRequest(contentResolver, uris, on) } },
        openElsewhere = ::play,
        edited = { version++ },
        move = ::move,
        copy = ::copy,
    )

    private fun share(items: List<MediaItem>) {
        val uris = items.map { it.uri() }
        val send = Intent(if (items.size == 1) Intent.ACTION_SEND else Intent.ACTION_SEND_MULTIPLE)
            .setType(if (items.all { it.video }) "video/*" else if (items.none { it.video }) "image/*" else "*/*")
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        if (uris.size == 1) send.putExtra(Intent.EXTRA_STREAM, uris.single())
        else send.putParcelableArrayListExtra(Intent.EXTRA_STREAM, ArrayList(uris))
        // Every file needs to be in the clip for the other app to be allowed to read it.
        send.clipData = ClipData.newRawUri(null, uris.first()).apply { uris.drop(1).forEach { addItem(ClipData.Item(it)) } }
        runCatching { startActivity(Intent.createChooser(send, null)) }
    }

    /** Android shows its own confirmation, and says no for us if the person does. */
    private fun ask(items: List<MediaItem>, request: (List<Uri>) -> PendingIntent) {
        // Android takes at most 2,000 at a time.
        val intent = runCatching { request(items.take(2000).map { it.uri() }) }.getOrNull() ?: return
        changeRequest.launch(IntentSenderRequest.Builder(intent.intentSender).build())
    }

    private fun play(item: MediaItem) {
        runCatching {
            val view = Intent(Intent.ACTION_VIEW).setDataAndType(item.uri(), "video/*").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            // Gallery opens videos too, and has just failed at this one.
            startActivity(Intent.createChooser(view, null).putExtra(Intent.EXTRA_EXCLUDE_COMPONENTS, arrayOf(componentName)))
        }
    }

    private fun openAppInfo() {
        startActivity(
            Intent(
                android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                android.net.Uri.fromParts("package", packageName, null),
            ),
        )
    }
}
