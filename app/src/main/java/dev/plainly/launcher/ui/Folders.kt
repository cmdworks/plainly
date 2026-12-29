package dev.plainly.launcher.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import dev.plainly.launcher.apps.AppEntry
import dev.plainly.launcher.layout.Folder

/** The first four apps, small, on a tile. */
@Composable
fun FolderIcon(apps: List<AppEntry>, icons: AppIcons, size: Dp, modifier: Modifier = Modifier) = Column(
    modifier.size(size).soft(Leaf).clip(Leaf)
        .background(MaterialTheme.colorScheme.surface).padding(size * 0.12f),
    verticalArrangement = Arrangement.spacedBy(size * 0.06f),
) {
    apps.take(4).chunked(2).forEach { row ->
        Row(horizontalArrangement = Arrangement.spacedBy(size * 0.06f)) {
            row.forEach { icons.Icon(it, size * 0.35f, tile = LocalLook.current.ground) }
        }
    }
}

@Composable
fun FolderDialog(
    folder: Folder,
    apps: List<AppEntry>,
    icons: AppIcons,
    onRename: (String) -> Unit,
    onLaunch: (AppEntry) -> Unit,
    onTakeOut: (AppEntry) -> Unit,
    onDismiss: () -> Unit,
) {
    var name by remember { mutableStateOf(folder.name) }
    var menuFor by remember { mutableStateOf<String?>(null) }
    // A field only once the name is tapped, so opening a folder never raises the keyboard.
    var naming by remember { mutableStateOf(false) }
    // Saved when the folder closes, not on every letter.
    val save = { if (name.isNotBlank() && name != folder.name) onRename(name.trim()) }
    Dialog(onDismissRequest = { save(); onDismiss() }) {
        Surface(shape = RoundedCornerShape(28.dp, 28.dp, 10.dp, 28.dp)) {
            Column(Modifier.padding(16.dp)) {
                val color = MaterialTheme.colorScheme.onSurface
                val title = TitleText.copy(color = color, fontSize = 26.sp, lineHeight = 32.sp, textAlign = TextAlign.Center)
                if (!naming) Text(
                    name, style = title,
                    modifier = Modifier.fillMaxWidth().clickable(onClickLabel = t("Rename folder")) { naming = true }
                        .padding(8.dp),
                ) else BasicTextField(
                    name, { name = it.take(30) }, singleLine = true, cursorBrush = SolidColor(color),
                    textStyle = title,
                    modifier = Modifier.fillMaxWidth().padding(8.dp).semantics { contentDescription = t("Folder name") },
                )
                Column(Modifier.heightIn(max = 360.dp).verticalScroll(rememberScrollState())) {
                    apps.chunked(3).forEach { row ->
                        Row(Modifier.fillMaxWidth()) {
                            row.forEach { app ->
                                Column(
                                    Modifier.weight(1f)
                                        .combinedClickable(
                                            onClick = { save(); onLaunch(app) }, onLongClick = { menuFor = app.key },
                                        )
                                        .semantics { contentDescription = app.label }
                                        .padding(vertical = 10.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                ) {
                                    icons.Icon(app, 56.dp, tile = LocalLook.current.ground)
                                    Text(app.label, Modifier.padding(top = 6.dp), fontSize = 13.sp, lineHeight = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    AppMenu(
                                        menuFor == app.key,
                                        listOf(MenuAction(t("Remove from folder"), glyph = Glyph.MOVE) { save(); onTakeOut(app) }),
                                    ) { menuFor = null }
                                }
                            }
                            repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
                        }
                    }
                }
            }
        }
    }
}
