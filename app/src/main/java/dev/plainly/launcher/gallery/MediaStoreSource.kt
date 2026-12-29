package dev.plainly.launcher.gallery

import android.content.ContentResolver
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Bundle
import android.os.Environment
import android.provider.MediaStore
import android.provider.MediaStore.Files.FileColumns
import android.util.LruCache
import android.util.Size
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.net.toUri
import dev.plainly.launcher.ui.sizeLabel
import dev.plainly.launcher.ui.timeLabel
import java.text.DateFormat
import java.util.Date

private val FILES: Uri get() = MediaStore.Files.getContentUri(MediaStore.VOLUME_EXTERNAL)

fun MediaItem.uri(): Uri = from?.toUri() ?: ContentUris.withAppendedId(
    if (video) MediaStore.Video.Media.EXTERNAL_CONTENT_URI else MediaStore.Images.Media.EXTERNAL_CONTENT_URI, id,
)

/** Everything Android lets us see. Call off the main thread. */
fun loadMedia(context: Context): List<MediaItem> {
    val columns = arrayOf(
        FileColumns._ID, FileColumns.MEDIA_TYPE, FileColumns.DATE_TAKEN, FileColumns.DATE_ADDED,
        FileColumns.BUCKET_DISPLAY_NAME, FileColumns.IS_FAVORITE, FileColumns.IS_TRASHED,
        FileColumns.SIZE, FileColumns.RELATIVE_PATH,
    )
    val found = mutableListOf<MediaItem>()
    runCatching {
        context.contentResolver.query(
            FILES, columns,
            Bundle().apply {
                putString(
                    ContentResolver.QUERY_ARG_SQL_SELECTION,
                    "${FileColumns.MEDIA_TYPE} IN (${FileColumns.MEDIA_TYPE_IMAGE}, ${FileColumns.MEDIA_TYPE_VIDEO})",
                )
                putInt(MediaStore.QUERY_ARG_MATCH_TRASHED, MediaStore.MATCH_INCLUDE)
            },
            null,
        )?.use {
            while (it.moveToNext()) {
                // Screenshots and downloads often have no "taken" date; "added" is in seconds.
                val taken = it.getLong(2).takeIf { t -> t > 0 } ?: (it.getLong(3) * 1000)
                found += MediaItem(
                    it.getLong(0), taken, it.getString(4) ?: "Other", it.getInt(1) == FileColumns.MEDIA_TYPE_VIDEO,
                    favourite = it.getInt(5) == 1, trashed = it.getInt(6) == 1,
                    size = it.getLong(7), folder = it.getString(8).orEmpty(),
                )
            }
        }
    }
    return newestFirst(found)
}

/** Small pictures for the grid, kept while there is memory to spare. */
object Thumbnails {
    private val cache = object : LruCache<Long, ImageBitmap>((Runtime.getRuntime().maxMemory() / 8 / 1024).toInt()) {
        override fun sizeOf(key: Long, value: ImageBitmap) = value.width * value.height * 4 / 1024
    }

    fun cached(item: MediaItem): ImageBitmap? = if (item.from != null) null else cache.get(item.id)

    fun load(context: Context, item: MediaItem): ImageBitmap? = cached(item) ?: runCatching {
        context.contentResolver.loadThumbnail(item.uri(), Size(320, 320), null).asImageBitmap()
    }.getOrNull()?.also { if (item.from == null) cache.put(item.id, it) }
}

/** The photo at up to [max] pixels on its long side, the right way up. */
fun loadPhoto(context: Context, item: MediaItem, max: Int, editable: Boolean = false): ImageBitmap? = runCatching {
    ImageDecoder.decodeBitmap(ImageDecoder.createSource(context.contentResolver, item.uri())) { decoder, info, _ ->
        if (editable) decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
        val scale = max.toFloat() / maxOf(info.size.width, info.size.height)
        if (scale < 1f) decoder.setTargetSize(
            (info.size.width * scale).toInt().coerceAtLeast(1), (info.size.height * scale).toInt().coerceAtLeast(1),
        )
    }.asImageBitmap()
}.getOrNull()

/** Date, name, size and place, one per line. Call off the main thread. */
fun loadDetails(context: Context, item: MediaItem): String {
    val lines = mutableListOf(DateFormat.getDateTimeInstance(DateFormat.LONG, DateFormat.SHORT).format(Date(item.taken)))
    runCatching {
        val columns = arrayOf(
            FileColumns.DISPLAY_NAME, FileColumns.SIZE, FileColumns.WIDTH, FileColumns.HEIGHT,
            FileColumns.RELATIVE_PATH, FileColumns.DURATION,
        )
        context.contentResolver.query(item.uri(), columns, null, null)?.use {
            if (!it.moveToFirst()) return@use
            it.getString(0)?.let(lines::add)
            lines += listOfNotNull(
                "${it.getInt(2)} × ${it.getInt(3)}".takeIf { _ -> it.getInt(2) > 0 },
                timeLabel(it.getLong(5)).takeIf { _ -> item.video && it.getLong(5) > 0 },
                sizeLabel(it.getLong(1)),
            ).joinToString("  ·  ")
            it.getString(4)?.let(lines::add)
        }
    }
    return lines.joinToString("\n")
}

/** Makes the edits to the full photo and saves them as a new one. Call off the main thread. */
fun saveEdited(context: Context, item: MediaItem, edits: Edits): Uri? = try {
    // Larger than this would not fit in memory on many phones.
    loadPhoto(context, item, 4096, editable = true)?.let { saveImage(context, "Edited", render(it.asAndroidBitmap(), edits)) }
} catch (e: OutOfMemoryError) {
    null
}

/** A new photo in Pictures/Plainly, or null if it could not be saved. */
fun saveImage(context: Context, name: String, picture: Bitmap): Uri? =
    saveNew(context, MediaStore.Images.Media.EXTERNAL_CONTENT_URI, "${name}_${System.currentTimeMillis()}.jpg", "image/jpeg", Environment.DIRECTORY_PICTURES) { made ->
        check(context.contentResolver.openOutputStream(made)!!.use { picture.compress(Bitmap.CompressFormat.JPEG, 95, it) })
    }

/** Nobody sees the new file until [write] is done; if it fails there is none. */
fun saveNew(context: Context, into: Uri, name: String, type: String, folder: String, write: (Uri) -> Unit): Uri? {
    val resolver = context.contentResolver
    var made: Uri? = null
    fun undo() { made?.let { runCatching { resolver.delete(it, null, null) } } }
    return try {
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, name)
            put(MediaStore.MediaColumns.MIME_TYPE, type)
            put(MediaStore.MediaColumns.RELATIVE_PATH, "$folder/Plainly")
            put(MediaStore.MediaColumns.IS_PENDING, 1)
        }
        made = resolver.insert(into, values) ?: return null
        write(made)
        check(resolver.update(made, ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }, null, null) > 0)
        made
    } catch (e: Exception) {
        undo()
        null
    } catch (e: OutOfMemoryError) {
        undo()
        null
    }
}
