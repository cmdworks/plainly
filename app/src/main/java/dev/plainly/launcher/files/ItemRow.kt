package dev.plainly.launcher.files

import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.plainly.launcher.ui.*
import java.text.DateFormat
import java.util.Date

/** A name being typed, and what to do with it. */
class Naming(val title: String, val start: String, val use: (String) -> Unit)

/** What a row shows of a file or folder. [date] 0 when it isn't known. */
data class RowInfo(val name: String, val isFolder: Boolean, val size: Long, val date: Long)

@Composable
fun Empty(text: String) = Detail(text, Modifier.padding(horizontal = 24.dp))

@Composable
fun ItemRow(row: RowInfo, picked: Boolean, detail: String?, onHold: () -> Unit, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val date = if (row.date > 0) DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(row.date)) else null
    Row(
        Modifier.fillMaxWidth().background(if (picked) LocalLook.current.ground else colors.background)
            .combinedClickable(onLongClickLabel = t("Select"), onLongClick = onHold, onClick = onClick)
            .semantics { selected = picked }.heightIn(min = 60.dp).padding(24.dp, 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.width(48.dp)) {
            when {
                picked -> Box(Modifier.size(28.dp).background(Ember, CircleShape), Alignment.Center) { LineIcon(Glyph.CHECK, 18.dp, color = OnEmber) }
                row.isFolder -> LineIcon(Glyph.FILES, 28.dp, color = colors.onSurface)
                else -> Text(
                    row.name.substringAfterLast('.', "").take(4).uppercase().ifEmpty { "–" }, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                    maxLines = 1, color = colors.onSurfaceVariant,
                )
            }
        }
        Column(Modifier.weight(1f)) {
            Text(row.name, maxLines = 1, overflow = TextOverflow.MiddleEllipsis, fontWeight = FontWeight.Medium)
            listOfNotNull(detail, date).takeIf { it.isNotEmpty() }?.let { Detail(it.joinToString(", "), maxLines = 1) }
        }
        if (!row.isFolder) Text(sizeLabel(row.size), Modifier.padding(start = 12.dp), fontSize = 14.sp, color = colors.onSurfaceVariant, maxLines = 1)
    }
}
