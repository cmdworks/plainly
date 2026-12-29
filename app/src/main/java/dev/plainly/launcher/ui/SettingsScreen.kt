package dev.plainly.launcher.ui

import androidx.compose.ui.graphics.Color
import dev.plainly.launcher.layout.homeLook
import dev.plainly.launcher.layout.IconSize
import dev.plainly.launcher.layout.HomeLook
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.plainly.launcher.BuiltIn

@Composable
fun SettingsScreen(
    theme: ThemeMode, onTheme: (ThemeMode) -> Unit, onGestures: () -> Unit, onSetDefault: () -> Unit,
    apps: List<Pair<BuiltIn, Boolean>>, onApp: (BuiltIn, Boolean) -> Unit, onLicences: () -> Unit,
    wallpaper: Boolean, onWallpaper: (Boolean) -> Unit,
    onBackUp: () -> Unit, onRestore: () -> Unit,
    onHidden: () -> Unit, onWidgets: () -> Unit,
    clock: Boolean, onClock: (Boolean) -> Unit,
    onAccent: (Accent) -> Unit = {}, onIconShape: (IconShape) -> Unit = {}, onHome: (HomeLook) -> Unit = {}, onPerson: () -> Unit = {},
) {
    Page(t("Settings")) {
        Group(t("Look")) {
            FlowRow(Modifier.fillMaxWidth().padding(horizontal = 12.dp).selectableGroup()) {
                listOf(ThemeMode.SYSTEM to t("Follow phone"), ThemeMode.LIGHT to t("Light"), ThemeMode.DARK to t("Dark"))
                    .forEach { (mode, label) -> Choice(label, mode == theme) { onTheme(mode) } }
            }
            GroupName(t("Colour"))
            FlowRow(Modifier.fillMaxWidth().padding(horizontal = 12.dp).selectableGroup()) {
                Accent.entries.forEach { one -> ColourDot(one.label, one.dot, one == accent) { onAccent(one) } }
            }
            GroupName(t("Icon shape"))
            FlowRow(Modifier.fillMaxWidth().padding(horizontal = 12.dp).selectableGroup()) {
                IconShape.entries.forEach { one -> Choice(one.label, one == iconShape) { onIconShape(one) } }
            }
            GroupName(t("Icon size"))
            FlowRow(Modifier.fillMaxWidth().padding(horizontal = 12.dp).selectableGroup()) {
                IconSize.entries.forEach { one -> Choice(t(one.label), one == homeLook.size) { onHome(homeLook.copy(size = one)) } }
            }
            GroupName(t("Icons in a row"))
            FlowRow(Modifier.fillMaxWidth().padding(horizontal = 12.dp).selectableGroup()) {
                (4..5).forEach { one -> Choice("$one", one == homeLook.columns) { onHome(homeLook.copy(columns = one)) } }
            }
            SwitchRow(t("Names under icons"), homeLook.names) { onHome(homeLook.copy(names = it)) }
            SwitchRow(t("Icons in one colour"), homeLook.oneColour) { onHome(homeLook.copy(oneColour = it)) }
            SwitchRow(t("Show wallpaper"), wallpaper, onChange = onWallpaper)
            SwitchRow(t("Show clock on home"), clock, onChange = onClock)
        }
        Hairline()
        Group(t("Built-in apps")) {
            apps.forEach { (app, on) -> SwitchRow(app.label, on, app.uses, app.glyph) { onApp(app, it) } }
        }
        Hairline()
        Group(t("Home screen")) {
            TextRow(t("Add widget"), onClick = onWidgets)
            TextRow(t("Add a person"), onClick = onPerson)
            TextRow(t("Gestures"), onClick = onGestures)
            TextRow(t("Hidden apps"), onClick = onHidden)
            TextRow(t("Set as default home app"), accent = true, onClick = onSetDefault)
        }
        Hairline()
        Group(t("Your setup")) {
            TextRow(t("Back up to a file"), onClick = onBackUp)
            TextRow(t("Restore from a file"), onClick = onRestore)
            TextRow(t("Open-source licences"), onClick = onLicences)
        }
    }
}

/** A colour to choose, with a ring around the chosen one. */
@Composable
fun ColourDot(label: String, colour: Color, on: Boolean, onClick: () -> Unit) = Box(
    Modifier.size(48.dp).selectable(on, role = Role.RadioButton, onClick = onClick).semantics { contentDescription = label },
    Alignment.Center,
) {
    if (on) Box(Modifier.size(38.dp).border(2.dp, MaterialTheme.colorScheme.onSurface, CircleShape))
    Box(Modifier.size(26.dp).background(colour, CircleShape).border(1.dp, MaterialTheme.colorScheme.outlineVariant, CircleShape))
}

/** A screen that is one long list, with the way back at the bottom. */
@Composable
fun Page(title: String, detail: String? = null, bar: @Composable () -> Unit = { BackDot() }, content: @Composable ColumnScope.() -> Unit) =
    Frame(bar) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
            Title(title, detail)
            content()
            Spacer(Modifier.height(BAR_ROOM))
        }
    }

@Composable
fun Group(name: String? = null, content: @Composable ColumnScope.() -> Unit) = Column(Modifier.fillMaxWidth()) {
    if (name != null) GroupName(name)
    content()
}

@Composable
internal fun SwitchRow(
    label: String, on: Boolean, detail: String? = null, glyph: Glyph? = null, onChange: (Boolean) -> Unit,
) = Row(
    Modifier.fillMaxWidth().heightIn(min = 58.dp).toggleable(on, role = Role.Switch, onValueChange = onChange)
        .padding(horizontal = 24.dp, vertical = 6.dp),
    verticalAlignment = Alignment.CenterVertically,
) {
    if (glyph != null) LineIcon(glyph, 28.dp, Modifier.padding(end = 16.dp).requiredSize(28.dp), MaterialTheme.colorScheme.onSurface)
    Column(Modifier.weight(1f).padding(end = 16.dp)) {
        Text(label, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (detail != null) Text(detail, fontSize = 14.sp, lineHeight = 18.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    LineSwitch(on)
}

/** A tappable line, with an optional current value or tick on the right. */
@Composable
fun TextRow(label: String, value: String? = null, accent: Boolean = false, onClick: () -> Unit) = Row(
    Modifier.fillMaxWidth().heightIn(min = 52.dp).clickable(onClick = onClick).padding(horizontal = 24.dp, vertical = 6.dp),
    verticalAlignment = Alignment.CenterVertically,
) {
    Text(
        label, Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.Medium,
        color = if (accent) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
    )
    if (value != null) Text(
        value, Modifier.padding(start = 12.dp).widthIn(max = 200.dp), textAlign = TextAlign.End,
        color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis,
    )
}

/** A line to choose, with the dot at the chosen one. */
@Composable
fun PickRow(label: String, on: Boolean, onClick: () -> Unit) = Row(
    Modifier.fillMaxWidth().heightIn(min = 52.dp).selectable(on, role = Role.RadioButton, onClick = onClick).padding(horizontal = 24.dp),
    verticalAlignment = Alignment.CenterVertically,
) {
    Text(label, Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.Medium)
    if (on) LineIcon(Glyph.CHECK, 22.dp, color = MaterialTheme.colorScheme.primary)
}

@Composable
fun LicencesScreen() {
    val context = LocalContext.current
    val text = remember { context.assets.open("licences.txt").bufferedReader().use { it.readText() } }
    Page(t("Licences")) { Text(text, Modifier.padding(horizontal = 24.dp), fontSize = 14.sp, lineHeight = 20.sp) }
}
