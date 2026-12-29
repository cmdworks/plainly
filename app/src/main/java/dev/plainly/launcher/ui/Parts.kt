package dev.plainly.launcher.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp

data class MenuAction(val label: String, val danger: Boolean = false, val glyph: Glyph? = null, val run: () -> Unit)

/** A panel beside what was held or tapped. */
@Composable
fun AppMenu(expanded: Boolean, actions: List<MenuAction>, onDismiss: () -> Unit) {
    val signs = actions.any { it.glyph != null }
    DropdownMenu(
        expanded = expanded, onDismissRequest = onDismiss, offset = DpOffset(0.dp, 6.dp),
        shape = RoundedCornerShape(8.dp, 28.dp, 28.dp, 28.dp),
        containerColor = MaterialTheme.colorScheme.surface, shadowElevation = 10.dp,
    ) {
        actions.forEach { action ->
            val color = if (action.danger) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface
            DropdownMenuItem(
                text = { Text(action.label, color = color, style = MaterialTheme.typography.bodyLarge) },
                leadingIcon = if (!signs) null else {
                    {
                        // An app's own shortcuts have no sign of ours, so they get the dot.
                        if (action.glyph != null) LineIcon(action.glyph, 22.dp, color = color)
                        else Box(Modifier.size(22.dp), Alignment.Center) { Box(Modifier.size(6.dp).background(Ember, CircleShape)) }
                    }
                },
                onClick = { onDismiss(); action.run() },
                modifier = Modifier.defaultMinSize(minWidth = 190.dp, minHeight = 52.dp),
                contentPadding = PaddingValues(horizontal = 20.dp),
            )
        }
    }
}
