package dev.plainly.launcher.ui

import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.ColorFilter
import dev.plainly.launcher.layout.homeLook
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.LauncherApps
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.AdaptiveIconDrawable
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.os.Process
import android.os.UserManager
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.unit.Dp
import androidx.core.graphics.createBitmap
import androidx.core.graphics.scale
import dev.plainly.launcher.BuiltIn
import dev.plainly.launcher.apps.AppEntry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap

/** The [icon]'s background becomes [paper] and what is drawn on it [ink], whichever of the two is lighter. */
fun oneColour(icon: Bitmap, ink: Color, paper: Color): ColorFilter {
    val side = 24
    val small = icon.scale(side, side)
    fun light(x: Int, y: Int) = small.getPixel(x, y).takeIf { it ushr 24 > 200 }?.let { Color(it) }?.run { red * 0.213f + green * 0.715f + blue * 0.072f }
    val all = (0 until side).flatMap { x -> (0 until side).mapNotNull { y -> light(x, y)?.let { Triple(x, y, it) } } }
    val edge = all.filter { (x, y) -> minOf(x, y, side - 1 - x, side - 1 - y) in 1..3 }.map { it.third }.sorted()
    val tile = edge.getOrElse(edge.size / 2) { 0f }
    val above = (all.maxOfOrNull { it.third } ?: 1f) - tile
    val below = (all.minOfOrNull { it.third } ?: 0f) - tile
    // At least a little apart, so a nearly plain icon is not blown up into noise.
    val apart = if (above >= -below) above.coerceAtLeast(0.2f) else below.coerceAtMost(-0.2f)
    fun row(ink: Float, paper: Float) = ((ink - paper) / apart).let { floatArrayOf(it * 0.213f, it * 0.715f, it * 0.072f, 0f, (paper - it * tile) * 255) }
    return ColorFilter.colorMatrix(
        ColorMatrix(row(ink.red, paper.red) + row(ink.green, paper.green) + row(ink.blue, paper.blue) + floatArrayOf(0f, 0f, 0f, 1f, 0f)),
    )
}

/** Loads each icon once, off the main thread. */
class AppIcons(private val context: Context) {
    private val cache = ConcurrentHashMap<String, ImageBitmap>()
    private val generation = mutableIntStateOf(0)

    fun forget(packageName: String) {
        cache.keys.removeAll { it.startsWith("$packageName/") }
        generation.intValue++
    }

    private fun load(app: AppEntry): ImageBitmap? = runCatching {
        val launcherApps = context.getSystemService(LauncherApps::class.java)
        val intent = Intent().setComponent(ComponentName(app.packageName, app.activityName))
        val users = context.getSystemService(UserManager::class.java)
        val user = app.user?.let(users::getUserForSerialNumber) ?: Process.myUserHandle()
        val info = launcherApps.resolveActivity(intent, user) ?: return null
        val icon = render(info.getIcon(context.resources.displayMetrics.densityDpi))
        if (app.user == null) icon
        // Android's briefcase or copy badge, so the two copies can be told apart.
        else render(context.packageManager.getUserBadgedIcon(BitmapDrawable(context.resources, icon.asAndroidBitmap()), user))
    }.getOrNull()

    /** Call off the main thread. */
    fun preload(apps: List<AppEntry>) {
        apps.forEach { app -> if (!cache.containsKey(app.key)) load(app)?.let { cache[app.key] = it } }
    }

    private fun render(icon: Drawable): ImageBitmap {
        val size = (64 * context.resources.displayMetrics.density).toInt()
        val bitmap: Bitmap = createBitmap(size, size)
        val canvas = Canvas(bitmap)
        if (icon is AdaptiveIconDrawable) {
            // Draw the layers ourselves so every icon gets the same shape, not the phone maker's mask.
            val inset = size / 4
            listOfNotNull(icon.background, icon.foreground).forEach {
                it.setBounds(-inset, -inset, size + inset, size + inset)
                it.draw(canvas)
            }
        } else {
            icon.setBounds(0, 0, size, size)
            icon.draw(canvas)
        }
        return bitmap.asImageBitmap()
    }

    /** Plainly's own apps are drawn on [tile]; every other app keeps its picture, in the same shape. */
    @Composable
    fun Icon(app: AppEntry, size: Dp, modifier: Modifier = Modifier, tile: Color = MaterialTheme.colorScheme.surface) {
        val own = if (app.packageName != context.packageName) null else BuiltIn.of(app)?.glyph ?: Glyph.SETTINGS
        if (own != null) return GlyphTile(own, size, modifier, tile)
        val version = generation.intValue
        val image by produceState(cache[app.key], app.key, version) {
            value = cache[app.key] ?: withContext(Dispatchers.IO) { load(app) }?.also { cache[app.key] = it }
        }
        val shaped = modifier.size(size).clip(Leaf)
        val bitmap = image
        val ink = MaterialTheme.colorScheme.primary
        val paper = MaterialTheme.colorScheme.surface
        val filter = remember(bitmap, homeLook.oneColour, ink, paper) { if (homeLook.oneColour && bitmap != null) oneColour(bitmap.asAndroidBitmap(), ink, paper) else null }
        if (bitmap != null) Image(bitmap, contentDescription = null, modifier = shaped, colorFilter = filter)
        else Box(shaped.background(MaterialTheme.colorScheme.outlineVariant))
    }
}
