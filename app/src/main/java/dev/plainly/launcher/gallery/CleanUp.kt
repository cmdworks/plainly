package dev.plainly.launcher.gallery

import dev.plainly.launcher.ui.t
import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.plainly.launcher.ui.BAR_ROOM
import dev.plainly.launcher.ui.BackDot
import dev.plainly.launcher.ui.Bar
import dev.plainly.launcher.ui.BarButton
import dev.plainly.launcher.ui.BarText
import dev.plainly.launcher.ui.Detail
import dev.plainly.launcher.ui.Frame
import dev.plainly.launcher.ui.Glyph
import dev.plainly.launcher.ui.GroupName
import dev.plainly.launcher.ui.Hairline
import dev.plainly.launcher.ui.Title
import dev.plainly.launcher.ui.sizeLabel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import java.security.MessageDigest

fun largest(items: List<MediaItem>) = items.filter { !it.trashed && it.size > 0 }.sortedByDescending { it.size }.take(50)

/**
 * Files that are the same in every byte, the one to keep first: a favourite, else the oldest.
 * [print] reads a whole file, so it is only asked for files of exactly the same size.
 */
fun duplicates(items: List<MediaItem>, print: (MediaItem) -> String?): List<List<MediaItem>> =
    items.filter { !it.trashed && it.size > 0 }.groupBy { it.size to it.video }.values.filter { it.size > 1 }
        .flatMap { same -> same.mapNotNull { item -> print(item)?.let { it to item } }.groupBy({ it.first }, { it.second }).values }
        .filter { it.size > 1 }
        .map { same -> same.sortedWith(compareByDescending<MediaItem> { it.favourite }.thenBy { it.taken }.thenBy { it.id }) }
        .sortedByDescending { it[0].size * (it.size - 1) }

/** Null if it can't be read, or [alive] says to stop. */
private fun fingerprint(context: Context, item: MediaItem, alive: () -> Boolean): String? = runCatching {
    val digest = MessageDigest.getInstance("SHA-256")
    context.contentResolver.openInputStream(item.uri())!!.use { input ->
        val part = ByteArray(256 * 1024)
        while (true) {
            if (!alive()) return null
            val count = input.read(part)
            if (count < 0) break
            digest.update(part, 0, count)
        }
    }
    digest.digest().joinToString("") { "%02x".format(it) }
}.getOrNull()

/** The largest files and exact copies, to delete together. */
@Composable
fun CleanUp(
    items: List<MediaItem>, onDelete: (List<MediaItem>) -> Unit, print: ((MediaItem) -> String?)? = null, onClose: () -> Unit,
) {
    val context = LocalContext.current
    var picked by remember { mutableStateOf(emptySet<Long>()) }
    val chosen = items.filter { it.id in picked && !it.trashed }
    BackHandler { if (chosen.isEmpty()) onClose() else picked = emptySet() }
    val large = remember(items) { largest(items) }
    /** Null while looking. */
    val copies by produceState<List<List<MediaItem>>?>(null, items) {
        value = withContext(Dispatchers.IO) { duplicates(items) { if (print != null) print(it) else fingerprint(context, it) { isActive } } }
    }
    fun toggle(item: MediaItem) { picked = if (item.id in picked) picked - item.id else picked + item.id }
    Frame(
        wide = true,
        bar = {
            if (chosen.isEmpty()) BackDot() else Bar {
                BarButton(Glyph.CLOSE, t("Cancel")) { picked = emptySet() }
                BarText(t("Delete"), danger = true) { onDelete(chosen); picked = emptySet() }
            }
        },
    ) {
        Title(
            if (chosen.isEmpty()) t("Free up space") else t("%s selected · %s", chosen.size, sizeLabel(chosen.sumOf { it.size })),
            t("Deleted items stay in Recently deleted for a while. Empty it to get the space back now."),
        )
        LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(bottom = BAR_ROOM)) {
            item(key = "copies") {
                Row(Modifier.fillMaxWidth().padding(end = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    GroupName(t("Exact copies"), Modifier.weight(1f))
                    if (!copies.isNullOrEmpty()) BarText(t("Select extras")) { picked = picked + copies.orEmpty().flatMap { it.drop(1) }.map { it.id } }
                }
                if (copies.isNullOrEmpty()) Detail(if (copies == null) t("Looking…") else t("None found"), Modifier.padding(24.dp, 4.dp))
            }
            items(copies.orEmpty(), key = { "copy ${it[0].id}" }) { same ->
                Column(Modifier.padding(vertical = 6.dp)) {
                    Detail(t("%s the same, %s each", same.size, sizeLabel(same[0].size)), Modifier.padding(horizontal = 24.dp))
                    Row(
                        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(24.dp, 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) { same.forEach { Thumbnail(it, Modifier.size(84.dp).clickable { toggle(it) }, it.id in picked) } }
                }
            }
            item(key = "large") { Hairline(); GroupName(t("Largest")) }
            items(large, key = { it.id }) { item ->
                Row(
                    Modifier.fillMaxWidth().clickable { toggle(item) }.padding(24.dp, 5.dp), verticalAlignment = Alignment.CenterVertically,
                ) {
                    Thumbnail(item, Modifier.size(56.dp), item.id in picked)
                    Column(Modifier.padding(start = 16.dp)) {
                        Text(sizeLabel(item.size), fontWeight = FontWeight.Medium)
                        Detail(item.album, maxLines = 1)
                    }
                }
            }
        }
    }
}
