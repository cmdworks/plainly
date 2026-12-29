package dev.plainly.launcher.notes

import dev.plainly.launcher.ui.t
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.plainly.launcher.ui.BAR_ROOM
import dev.plainly.launcher.ui.BackButton
import dev.plainly.launcher.ui.Bar
import dev.plainly.launcher.ui.BarText
import dev.plainly.launcher.ui.Frame
import dev.plainly.launcher.ui.Title

/** A text file from another app, to read. The file itself is never changed. */
@Composable
internal fun TextPage(name: String, text: String, onKeep: () -> Unit, onClose: () -> Unit) {
    BackHandler(onBack = onClose)
    // One piece per line: a single long text is slow to scroll.
    val lines = remember(text) { text.take(MAX_SHARED).lines() }
    Frame(bar = { Bar { BackButton(); BarText(t("Keep as a note"), enabled = text.isNotBlank(), onClick = onKeep) } }) {
        Title(name, if (text.length > MAX_SHARED) t("Only the first part is shown") else null)
        SelectionContainer(Modifier.weight(1f)) {
            LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(24.dp, 0.dp, 24.dp, BAR_ROOM)) { items(lines) { Text(it) } }
        }
    }
}
