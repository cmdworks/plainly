package dev.plainly.launcher.clock

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.service.dreams.DreamService
import android.text.format.DateFormat
import android.view.View
import androidx.core.content.ContextCompat
import androidx.core.content.res.ResourcesCompat
import dev.plainly.launcher.R
import java.time.Instant
import java.time.LocalTime
import java.util.Date

/** Android's screen saver, while the phone charges. Drawn once a minute. */
class NightClock : DreamService() {
    private var face: NightFace? = null
    private val tick = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) { face?.invalidate() }
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        isInteractive = false
        isFullscreen = true
        isScreenBright = false
        setContentView(NightFace(this).also { face = it })
        ContextCompat.registerReceiver(this, tick, IntentFilter(Intent.ACTION_TIME_TICK), ContextCompat.RECEIVER_NOT_EXPORTED)
    }

    override fun onDetachedFromWindow() {
        runCatching { unregisterReceiver(tick) }
        super.onDetachedFromWindow()
    }
}

/** The time, the next alarm and the day's dot, dim on black, moving a little each minute to spare the screen. */
class NightFace(context: Context) : View(context) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { typeface = ResourcesCompat.getFont(context, R.font.familjen_grotesk) }

    override fun onDraw(canvas: Canvas) {
        canvas.drawColor(Color.BLACK)
        val now = Instant.now()
        val minute = LocalTime.now().let { it.hour * 60 + it.minute }
        val unit = resources.displayMetrics.density
        val left = width * 0.08f + (minute * 7 % 11) * 3 * unit
        val middle = height * 0.44f + (minute * 5 % 13 - 6) * 4 * unit

        paint.color = Color.rgb(150, 158, 154)
        paint.textSize = minOf(width * 0.30f, height * 0.42f)
        canvas.drawText(DateFormat.format(if (DateFormat.is24HourFormat(context)) "H:mm" else "h:mm", Date.from(now)).toString(), left, middle, paint)
        Alarms.next(context, now)?.takeIf { it.isBefore(now.plusSeconds(86_400)) }?.let {
            paint.textSize = 18 * resources.displayMetrics.scaledDensityCompat()
            canvas.drawText("Alarm at ${clockTime(context, it)}", left, middle + 64 * unit, paint)
        }
        paint.color = Color.rgb(60, 66, 63)
        paint.strokeWidth = 1.5f * unit
        val line = middle + 28 * unit
        canvas.drawLine(0f, line, width.toFloat(), line, paint)
        paint.color = Color.rgb(170, 74, 42)
        canvas.drawCircle(width * minute / 1440f, line, 7 * unit, paint)
    }

    private fun android.util.DisplayMetrics.scaledDensityCompat() =
        android.util.TypedValue.applyDimension(android.util.TypedValue.COMPLEX_UNIT_SP, 1f, this)
}
