package dev.plainly.launcher.ui

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.MaterialTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.Composable

/** A message, or a question when [action] is given. [other] is the second answer; tapping outside is neither. */
data class Notice(
    val text: String, val action: String? = null, val other: String = t("Cancel"), val runOther: () -> Unit = {},
    val run: () -> Unit = {},
)

@Composable
fun NoticeDialog(notice: Notice, onDismiss: () -> Unit) = AlertDialog(
    onDismissRequest = onDismiss,
    shape = RoundedCornerShape(28.dp), containerColor = MaterialTheme.colorScheme.surface,
    text = { Text(notice.text, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface) },
    confirmButton = {
        BarText(notice.action ?: "OK", danger = notice.action?.contains(t("Delete")) == true) { onDismiss(); notice.run() }
    },
    dismissButton = if (notice.action == null) null else {
        { BarText(notice.other) { onDismiss(); notice.runOther() } }
    },
)
