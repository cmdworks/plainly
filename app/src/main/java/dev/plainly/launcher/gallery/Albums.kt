package dev.plainly.launcher.gallery

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.provider.MediaStore
import android.provider.MediaStore.MediaColumns

/** Moves each into [folder]; returns how many didn't go. Android must have said yes first. Off the main thread. */
fun moveTo(context: Context, items: List<MediaItem>, folder: String): Int = items.count { item ->
    val values = ContentValues().apply { put(MediaColumns.RELATIVE_PATH, folder) }
    runCatching { context.contentResolver.update(item.uri(), values, null, null) }.getOrDefault(0) < 1
}

/** Copies each into [folder]; returns how many didn't go. Nothing is overwritten. Off the main thread. */
fun copyTo(context: Context, items: List<MediaItem>, folder: String): Int = items.count { !copy(context, it, folder) }

private fun copy(context: Context, item: MediaItem, folder: String): Boolean {
    val resolver = context.contentResolver
    var made: Uri? = null
    return try {
        val columns = arrayOf(MediaColumns.DISPLAY_NAME, MediaColumns.MIME_TYPE, MediaColumns.DATE_TAKEN)
        val values = resolver.query(item.uri(), columns, null, null)!!.use {
            check(it.moveToFirst())
            ContentValues().apply {
                // Android gives it another name if this one is taken.
                put(MediaColumns.DISPLAY_NAME, it.getString(0))
                put(MediaColumns.MIME_TYPE, it.getString(1))
                if (!it.isNull(2)) put(MediaColumns.DATE_TAKEN, it.getLong(2))
                put(MediaColumns.RELATIVE_PATH, folder)
                put(MediaColumns.IS_PENDING, 1)
            }
        }
        val into = if (item.video) MediaStore.Video.Media.EXTERNAL_CONTENT_URI else MediaStore.Images.Media.EXTERNAL_CONTENT_URI
        val new = resolver.insert(into, values) ?: return false
        made = new
        resolver.openInputStream(item.uri())!!.use { from -> resolver.openOutputStream(new)!!.use { from.copyTo(it) } }
        check(resolver.update(new, ContentValues().apply { put(MediaColumns.IS_PENDING, 0) }, null, null) > 0)
        true
    } catch (e: Exception) {
        // Half a file is worse than none.
        made?.let { runCatching { resolver.delete(it, null, null) } }
        false
    }
}
