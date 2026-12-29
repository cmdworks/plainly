package dev.plainly.launcher.recorder

import dev.plainly.launcher.ui.t
import android.Manifest
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.net.Uri
import android.os.Build
import android.os.ParcelFileDescriptor
import android.os.SystemClock
import android.provider.MediaStore.Audio.Media
import android.view.WindowManager
import android.widget.Toast
import androidx.compose.runtime.*
import dev.plainly.launcher.BuiltInActivity
import dev.plainly.launcher.ui.Allowed
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.text.DateFormat
import java.util.Date
import kotlin.math.sqrt

private val STORE: Uri = Media.EXTERNAL_CONTENT_URI

/** One recording, written straight to the phone's audio files. */
private class Recording(private val context: Context) {
    private val uri: Uri
    private val file: ParcelFileDescriptor
    private val recorder: MediaRecorder
    private var since = 0L
    private var before = 0L
    var paused = false
        private set

    init {
        val name = "Recording " + DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date())
        val values = ContentValues().apply {
            put(Media.DISPLAY_NAME, name.replace(Regex("[/:]"), ".") + ".m4a")
            put(Media.MIME_TYPE, "audio/mp4")
            put(Media.RELATIVE_PATH, if (Build.VERSION.SDK_INT >= 31) "Recordings/Plainly" else "Music/Plainly")
            put(Media.IS_PENDING, 1)
        }
        uri = checkNotNull(context.contentResolver.insert(STORE, values))
        try {
            file = checkNotNull(context.contentResolver.openFileDescriptor(uri, "rw"))
            @Suppress("DEPRECATION")
            recorder = if (Build.VERSION.SDK_INT >= 31) MediaRecorder(context) else MediaRecorder()
            try {
                recorder.setAudioSource(MediaRecorder.AudioSource.MIC)
                recorder.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
                recorder.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
                recorder.setAudioSamplingRate(44_100)
                recorder.setAudioEncodingBitRate(96_000)
                recorder.setOutputFile(file.fileDescriptor)
                recorder.prepare()
                recorder.start()
            } catch (e: Exception) {
                recorder.release()
                file.close()
                throw e
            }
        } catch (e: Exception) {
            context.contentResolver.delete(uri, null, null)
            throw e
        }
        since = SystemClock.elapsedRealtime()
    }

    fun now() = Now(
        before + if (paused) 0 else SystemClock.elapsedRealtime() - since, paused,
        // Quiet speech is a small part of the full range; the root makes it visible.
        if (paused) 0f else runCatching { sqrt(recorder.maxAmplitude / 32767f) }.getOrDefault(0f),
    )

    fun togglePause() {
        if (paused) { recorder.resume(); since = SystemClock.elapsedRealtime() }
        else { recorder.pause(); before += SystemClock.elapsedRealtime() - since }
        paused = !paused
    }

    /** False if nothing was heard yet, in which case nothing is kept. */
    fun finish(): Boolean {
        val saved = runCatching { recorder.stop() }.isSuccess
        recorder.release()
        file.close()
        val resolver = context.contentResolver
        if (saved) resolver.update(uri, ContentValues().apply { put(Media.IS_PENDING, 0) }, null, null)
        else resolver.delete(uri, null, null)
        return saved
    }
}

private fun loadClips(context: Context): List<Clip> = runCatching {
    val columns = arrayOf(Media._ID, Media.DISPLAY_NAME, Media.DATE_ADDED, Media.DURATION, Media.SIZE)
    // Without a permission Android only shows an app the files it made itself.
    context.contentResolver.query(
        STORE, columns, "${Media.OWNER_PACKAGE_NAME} = ?", arrayOf(context.packageName), "${Media.DATE_ADDED} DESC",
    )!!.use {
        buildList {
            while (it.moveToNext()) add(
                Clip(it.getLong(0), it.getString(1).orEmpty().removeSuffix(".m4a"), it.getLong(2) * 1000, it.getLong(3), it.getLong(4)),
            )
        }
    }
}.getOrDefault(emptyList())

class RecorderActivity : BuiltInActivity() {
    private var recording by mutableStateOf<Recording?>(null)
    private var now by mutableStateOf<Now?>(null)
    private var player: MediaPlayer? = null
    private var playing by mutableStateOf<Playing?>(null)
    private var version by mutableIntStateOf(0)

    private val actions = RecorderActions(
        record = ::record,
        pause = { recording?.let { runCatching { it.togglePause() }; now = it.now() } },
        stop = ::saveRecording,
        play = ::play,
        seek = { at -> player?.seekTo(at.toInt()); playing = playing?.copy(position = at) },
        share = ::share,
        rename = { clip, name ->
            val safe = name.replace(Regex("[/\\\\:*?\"<>|]"), " ").trim()
            change { contentResolver.update(uri(clip), ContentValues().apply { put(Media.DISPLAY_NAME, "$safe.m4a") }, null, null) }
        },
        delete = { clip ->
            if (playing?.id == clip.id) silence()
            change { contentResolver.delete(uri(clip), null, null) }
        },
    )

    private fun uri(clip: Clip) = ContentUris.withAppendedId(STORE, clip.id)

    private fun change(run: () -> Int) {
        if (runCatching(run).getOrDefault(0) == 0) say(t("That could not be changed"))
        version++
    }

    private fun say(text: String) = Toast.makeText(this, text, Toast.LENGTH_SHORT).show()

    @Composable
    override fun Content() {
        Allowed(Manifest.permission.RECORD_AUDIO, t("Recorder needs the microphone. Recordings stay on your phone.")) {
            val clips by produceState(emptyList<Clip>(), version) { value = withContext(Dispatchers.IO) { loadClips(applicationContext) } }
            LaunchedEffect(recording) { while (true) { now = (recording ?: break).now(); delay(100) } }
            LaunchedEffect(playing?.id, playing?.paused) {
                while (playing?.paused == false) { player?.let { playing = playing?.copy(position = it.currentPosition.toLong()) }; delay(200) }
            }
            RecorderScreen(clips, now, playing, actions)
        }
    }

    private fun record() {
        if (recording != null) return
        silence()
        val started = runCatching { Recording(applicationContext) }.getOrNull() ?: return say(t("The microphone can't be used right now"))
        recording = started
        now = started.now()
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    }

    private fun saveRecording() {
        val done = recording ?: return
        recording = null
        now = null
        window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        if (!done.finish()) say(t("Too short to keep"))
        version++
    }

    private fun play(clip: Clip) {
        val current = player
        if (current != null && playing?.id == clip.id) {
            if (current.isPlaying) current.pause() else current.start()
            playing = playing?.copy(paused = !current.isPlaying)
            return
        }
        silence()
        val next = MediaPlayer()
        runCatching {
            next.setDataSource(this, uri(clip))
            next.setOnCompletionListener { silence() }
            next.prepare()
            next.start()
        }.onFailure { next.release(); return say(t("That recording can't be played")) }
        player = next
        playing = Playing(clip.id, 0, paused = false)
    }

    private fun silence() {
        player?.release()
        player = null
        playing = null
    }

    private fun share(clip: Clip) {
        val send = Intent(Intent.ACTION_SEND).setType("audio/mp4").putExtra(Intent.EXTRA_STREAM, uri(clip))
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        runCatching { startActivity(Intent.createChooser(send, null)) }
    }

    /** Nothing records or plays in the background. */
    override fun onStop() {
        saveRecording()
        silence()
        super.onStop()
    }
}
