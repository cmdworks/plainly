package dev.plainly.launcher.ui

import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.plainly.launcher.apps.AppEntry

@Composable
fun HiddenScreen(apps: List<AppEntry>, hidden: Set<String>, onHide: (String, Boolean) -> Unit) = Page(
    t("Hidden apps"), t("Hidden apps stay on your phone but leave the app list and search."),
) {
    Group { apps.forEach { app -> SwitchRow(app.label, app.key in hidden) { onHide(app.key, it) } } }
}
