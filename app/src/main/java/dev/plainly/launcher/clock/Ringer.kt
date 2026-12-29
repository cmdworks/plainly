package dev.plainly.launcher.clock

import dev.plainly.launcher.ui.t
import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.media.ToneGenerator
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.os.VibrationAttributes
import android.os.VibrationEffect
import android.os.Vibrator
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.core.net.toUri
import dev.plainly.launcher.R
import java.time.Instant

/** An alarm's sound counts as an alarm, so it plays through silent mode and at the alarm volume. */
private val asAlarm = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM)
    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build()

/** Alive only while an alarm rings. */
class Ringer : Service() {
    private var player: MediaPlayer? = null
    private var tone: ToneGenerator? = null
    private val main = Handler(Looper.getMainLooper())
    private var since = Instant.EPOCH

    private var place = NOTICE

    /**
     * Android ends every app's vibration as the screen turns off, so it starts again a moment later.
     * The ring screen comes back too if another app was in front: Android opens it only for a new notice.
     */
    private val screenOff = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            main.postDelayed({
                if (!RingActivity.inFront) {
                    place = if (place == NOTICE) NOTICE_AGAIN else NOTICE
                    runCatching { stay(notice(this@Ringer, now)) }
                }
                if (now.any { it.vibrate }) vibrate()
            }, SWELL, 1000)
        }
    }

    override fun onCreate() {
        super.onCreate()
        registerReceiver(screenOff, IntentFilter(Intent.ACTION_SCREEN_OFF))
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            SNOOZE -> { Alarms.snooze(this, now.map { it.id }); stopSelf() }
            START -> ring(intent.getIntArrayExtra(IDS)?.toSet().orEmpty())
            else -> stopSelf()
        }
        // Killed in the middle of ringing, it comes back and rings on.
        return START_REDELIVER_INTENT
    }

    private fun ring(ids: Set<Int>) {
        val fresh = Alarms.list(this).filter { it.id in ids }
        // Android wants to see the notice even if there is nothing left to ring for.
        now = (now + fresh).distinctBy { it.id }
        val notice = notice(this, now)
        runCatching { stay(notice) }.onFailure {
            // Not allowed to stay, for lack of the exact alarm permission: the notification rings by itself.
            fallback(this, now)
            return stopSelf()
        }
        if (now.isEmpty()) return stopSelf()
        since = Instant.now()
        silence()
        val alarm = fresh.lastOrNull() ?: now.last()
        play(listOfNotNull(alarm.sound?.toUri(), RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM), RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)), alarm.rising)
        if (now.any { it.vibrate }) vibrate()
        main.removeCallbacksAndMessages(GIVE_UP)
        main.postDelayed({ Alarms.missed(this, now, since); stopSelf() }, GIVE_UP, TIMEOUT)
    }

    private fun stay(notice: Notification) {
        if (Build.VERSION.SDK_INT >= 34) startForeground(place, notice, ServiceInfo.FOREGROUND_SERVICE_TYPE_SYSTEM_EXEMPTED)
        else startForeground(place, notice)
    }

    /** The first of [sounds] that plays. A chosen file may be gone, or still locked after a restart. */
    private fun play(sounds: List<Uri>, rising: Boolean) {
        val sound = sounds.firstOrNull() ?: return beep()
        val rest = sounds.drop(1)
        val next = MediaPlayer()
        player = next
        fun failed() {
            next.release()
            if (player === next) { player = null; play(rest, rising) }
        }
        runCatching {
            next.setAudioAttributes(asAlarm)
            next.setDataSource(this, sound)
            next.isLooping = true
            next.setOnErrorListener { _, _, _ -> failed(); true }
            next.setOnPreparedListener { it.start(); swell(it, if (rising) 0 else STEPS) }
            next.prepareAsync()
        }.onFailure { failed() }
    }

    /** From quiet to full over [STEPS] seconds. During a call it stays quiet. */
    private fun swell(playing: MediaPlayer, step: Int) {
        if (player !== playing) return
        val inCall = getSystemService(AudioManager::class.java).mode.let { it == AudioManager.MODE_IN_CALL || it == AudioManager.MODE_IN_COMMUNICATION }
        val at = step.coerceAtMost(STEPS) / STEPS.toFloat()
        val volume = if (inCall) 0.1f else 0.04f + 0.96f * at * at
        runCatching { playing.setVolume(volume, volume) }
        main.postDelayed({ swell(playing, step + 1) }, SWELL, 1000)
    }

    /** No sound file could be played at all. An alarm is never silent. */
    private fun beep() {
        tone = runCatching { ToneGenerator(AudioManager.STREAM_ALARM, 100) }.getOrNull()
        fun again() {
            tone?.startTone(ToneGenerator.TONE_CDMA_ALERT_CALL_GUARD, 1200) ?: return
            main.postDelayed(::again, SWELL, 2000)
        }
        again()
    }

    private fun vibrate() {
        val pattern = VibrationEffect.createWaveform(longArrayOf(1000, 600, 1000), 0)
        val vibrator = getSystemService(Vibrator::class.java)
        if (Build.VERSION.SDK_INT >= 33) vibrator.vibrate(pattern, VibrationAttributes.createForUsage(VibrationAttributes.USAGE_ALARM))
        else @Suppress("DEPRECATION") vibrator.vibrate(pattern, asAlarm)
    }

    private fun silence() {
        main.removeCallbacksAndMessages(SWELL)
        player?.release()
        player = null
        tone?.release()
        tone = null
        getSystemService(Vibrator::class.java).cancel()
    }

    override fun onDestroy() {
        unregisterReceiver(screenOff)
        silence()
        main.removeCallbacksAndMessages(null)
        now = emptyList()
        awake?.takeIf { it.isHeld }?.release()
        awake = null
        super.onDestroy()
    }

    companion object {
        private const val START = "start"
        private const val SNOOZE = "snooze"
        private const val STOP = "stop"
        private const val IDS = "ids"
        private const val NOTICE = 22
        private const val NOTICE_AGAIN = 24
        private const val STEPS = 40
        private const val TIMEOUT = 10 * 60_000L
        private val SWELL = Any()
        private val GIVE_UP = Any()

        /** What is ringing now. */
        var now by mutableStateOf<List<Alarm>>(emptyList())
            private set

        /** Keeps the phone from dozing off between Android's call and the first sound, and while ringing. */
        @SuppressLint("StaticFieldLeak")
        private var awake: PowerManager.WakeLock? = null

        fun start(context: Context, ids: List<Int>) {
            val lock = awake ?: context.applicationContext.getSystemService(PowerManager::class.java)
                .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "plainly:alarm").apply { setReferenceCounted(false) }
            awake = lock
            lock.acquire(TIMEOUT + 60_000)
            runCatching { ContextCompat.startForegroundService(context, command(context, START).putExtra(IDS, ids.toIntArray())) }
                .onFailure { fallback(context, Alarms.list(context).filter { it.id in ids }); lock.release() }
        }

        fun stop(context: Context) { context.stopService(command(context, STOP)) }

        fun snooze(context: Context) {
            Alarms.snooze(context, now.map { it.id })
            stop(context)
        }

        private fun command(context: Context, action: String) = Intent(context, Ringer::class.java).setAction(action)

        private fun later(context: Context, action: String) =
            PendingIntent.getService(context, 0, command(context, action), PendingIntent.FLAG_IMMUTABLE)

        private fun builder(context: Context, channel: String, ringing: List<Alarm>): Notification.Builder {
            val screen = PendingIntent.getActivity(
                context, 0, Intent(context, RingActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), PendingIntent.FLAG_IMMUTABLE,
            )
            return Notification.Builder(context, channel).setSmallIcon(R.drawable.ic_timer_status)
                .setContentTitle(ringing.firstOrNull { it.label.isNotBlank() }?.label ?: t("Alarm"))
                .setContentText(clockTime(context, Instant.now())).setCategory(Notification.CATEGORY_ALARM)
                .setVisibility(Notification.VISIBILITY_PUBLIC).setContentIntent(screen).setFullScreenIntent(screen, true)
        }

        private fun notice(context: Context, ringing: List<Alarm>): Notification {
            context.getSystemService(NotificationManager::class.java).createNotificationChannel(
                // The service makes the sound.
                NotificationChannel("alarm", t("Alarms"), NotificationManager.IMPORTANCE_HIGH).apply { setSound(null, null); setBypassDnd(true) },
            )
            return builder(context, "alarm", ringing).setOngoing(true)
                .addAction(Notification.Action.Builder(null, t("Snooze"), later(context, SNOOZE)).build())
                .addAction(Notification.Action.Builder(null, t("Stop"), later(context, STOP)).build())
                // Swiped away half asleep: come back in a while.
                .setDeleteIntent(later(context, SNOOZE)).build()
        }

        private fun fallback(context: Context, ringing: List<Alarm>) {
            val notices = context.getSystemService(NotificationManager::class.java)
            notices.createNotificationChannel(
                NotificationChannel("alarm_simple", t("Alarms without exact time"), NotificationManager.IMPORTANCE_HIGH).apply {
                    setSound(RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM), asAlarm)
                    enableVibration(true)
                },
            )
            val notice = builder(context, "alarm_simple", ringing).setContentIntent(openClock(context, "ALARM"))
                .setFullScreenIntent(openClock(context, "ALARM"), true).setAutoCancel(true).setTimeoutAfter(TIMEOUT).build()
            notice.flags = notice.flags or Notification.FLAG_INSISTENT
            notices.notify(NOTICE + 1, notice)
        }
    }
}
