package dev.plainly.launcher.notes

import dev.plainly.launcher.ui.t
import android.app.KeyguardManager
import android.content.Context
import android.content.Intent
import android.hardware.biometrics.BiometricManager.Authenticators
import android.hardware.biometrics.BiometricPrompt
import android.net.Uri
import android.os.Bundle
import android.os.CancellationSignal
import android.provider.OpenableColumns
import android.view.WindowManager
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.lifecycleScope
import dev.plainly.launcher.BuiltInActivity
import dev.plainly.launcher.PlainlyApp
import dev.plainly.launcher.ui.Notice
import dev.plainly.launcher.ui.NoticeDialog
import dev.plainly.launcher.widgets.savePhoto
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

class NotesActivity : BuiltInActivity() {
    private val state get() = (application as PlainlyApp).state
    private val unlocked = mutableStateOf<Long?>(null)
    private var notice by mutableStateOf<Notice?>(null)
    /** The note a photo is being picked for. */
    private var picking: Long? = null

    /** A note to show, asked for from home or made from what another app shared. */
    private var asked by mutableStateOf<Long?>(null)
    /** A text file another app opened with Notes: its name and what is in it. */
    private var file by mutableStateOf<Pair<String, String>?>(null)

    private val picker = registerForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        val id = picking
        picking = null
        if (uri == null || id == null) return@registerForActivityResult
        lifecycleScope.launch {
            val name = "$id-${System.currentTimeMillis()}.jpg"
            val saved = withContext(Dispatchers.IO) {
                state.notePhotos.mkdirs()
                savePhoto(applicationContext, uri, File(state.notePhotos, name), side = 2000)
            }
            if (!saved) notice = Notice(t("That photo could not be used."))
            else {
                val note = state.notes.firstOrNull { it.id == id } ?: Note(id, "", 0)
                val next = note.copy(photos = note.photos + name, edited = System.currentTimeMillis())
                state.changeNotes(listOf(next) + state.notes.filterNot { it.id == id })
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        picking = savedInstanceState?.getLong("picking")?.takeIf { it != 0L }
        if (savedInstanceState != null) {
            // Made again, as when the phone turns dark: a file is read again, but shared text is already a note.
            if (intent.action == Intent.ACTION_VIEW) take(intent)
            return
        }
        state.tidyNotes()
        // Coming back from the recent apps brings the old request again.
        if (intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY == 0) take(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        take(intent)
    }

    private fun take(intent: Intent) {
        file = null
        when (intent.action) {
            Intent.ACTION_SEND -> sharedNote(
                intent.getStringExtra(Intent.EXTRA_SUBJECT), intent.getCharSequenceExtra(Intent.EXTRA_TEXT)?.toString(), System.currentTimeMillis(),
            )?.let(::keep)
            Intent.ACTION_VIEW -> if (!intent.getBooleanExtra(KEPT, false)) intent.data?.let(::read)
            else -> asked = intent.getLongExtra(NOTE, 0).takeIf { it != 0L }
        }
    }

    private fun keep(note: Note) {
        state.changeNotes(listOf(note) + state.notes)
        asked = note.id
    }

    private fun read(uri: Uri) {
        lifecycleScope.launch {
            val found = withContext(Dispatchers.IO) { runCatching { readText(uri) }.getOrNull() }
            if (found == null) notice = Notice(t("That file could not be opened.")) else file = found
        }
    }

    private fun readText(uri: Uri): Pair<String, String> {
        val name = contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { if (it.moveToFirst()) it.getString(0) else null } ?: uri.lastPathSegment ?: "Text"
        // No more than is shown, however large the file is.
        val part = CharArray(MAX_SHARED + 1)
        var count = 0
        contentResolver.openInputStream(uri)!!.reader().use {
            while (count < part.size) count += it.read(part, count, part.size - count).takeIf { read -> read > 0 } ?: break
        }
        return name to String(part, 0, count)
    }

    @Composable
    override fun Content() {
        file?.let { (name, text) -> return TextPage(name, text, onKeep = { keepFile(name, text) }) { finish() } }
        NotesScreen(
            state.notes, state.notePhotos, state::changeNotes, ::unlock, ::share,
            onPickPhoto = {
                picking = it
                picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
            },
            unlocked = unlocked,
            asked = asked,
            onAsked = { asked = null },
            onSecret = { window.setFlags(if (it) WindowManager.LayoutParams.FLAG_SECURE else 0, WindowManager.LayoutParams.FLAG_SECURE) },
        )
        notice?.let { NoticeDialog(it) { notice = null } }
    }

    private fun keepFile(name: String, text: String) {
        file = null
        intent.putExtra(KEPT, true)
        sharedNote(name, text, System.currentTimeMillis())?.let(::keep)
    }

    private fun unlock(then: () -> Unit) {
        if (!getSystemService(KeyguardManager::class.java).isDeviceSecure) {
            notice = Notice(t("Locked notes use your phone's screen lock. Set one up in Android's settings first."))
            return
        }
        BiometricPrompt.Builder(this)
            .setTitle(t("Locked note"))
            .setAllowedAuthenticators(Authenticators.BIOMETRIC_WEAK or Authenticators.DEVICE_CREDENTIAL)
            .build()
            .authenticate(
                CancellationSignal(), mainExecutor,
                object : BiometricPrompt.AuthenticationCallback() {
                    override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult?) = then()
                },
            )
    }

    private fun share(text: String) {
        val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)
        runCatching { startActivity(Intent.createChooser(send, null)) }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putLong("picking", picking ?: 0)
    }

    override fun onStop() {
        // Choosing a photo is part of writing the note; anything else locks it again.
        if (picking == null) unlocked.value = null
        state.flushNotes()
        super.onStop()
    }

    companion object {
        private const val NOTE = "note"
        /** The file asked for has become a note. */
        private const val KEPT = "kept"

        fun open(context: Context, note: Long) = Intent(context, NotesActivity::class.java).putExtra(NOTE, note).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
}
