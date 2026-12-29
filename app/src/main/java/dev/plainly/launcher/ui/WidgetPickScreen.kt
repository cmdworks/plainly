package dev.plainly.launcher.ui

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.plainly.launcher.layout.WidgetKind

@Composable
fun WidgetPickScreen(others: List<String>, onOwn: (WidgetKind) -> Unit, onOther: (Int) -> Unit) = Page(t("Add widget")) {
    Group("Plainly") {
        TextRow(t("Clock")) { onOwn(WidgetKind.CLOCK) }
        TextRow(t("World clock")) { onOwn(WidgetKind.WORLD) }
        TextRow(t("Battery")) { onOwn(WidgetKind.BATTERY) }
        TextRow(t("Photo")) { onOwn(WidgetKind.PHOTO) }
        TextRow(t("Note")) { onOwn(WidgetKind.NOTE) }
        TextRow(t("Next alarm")) { onOwn(WidgetKind.ALARM) }
        TextRow(t("Today's events")) { onOwn(WidgetKind.CALENDAR) }
    }
    if (others.isNotEmpty()) {
        Hairline()
        Group(t("From your apps")) { others.forEachIndexed { index, label -> TextRow(label) { onOther(index) } } }
    }
}
