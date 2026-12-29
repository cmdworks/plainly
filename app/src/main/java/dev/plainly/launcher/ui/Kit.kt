package dev.plainly.launcher.ui

import androidx.compose.ui.semantics.heading
import dev.plainly.launcher.layout.homeLook
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.em
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.dropShadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.shadow.Shadow
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Room a list leaves at its end, so its last row clears the [Bar]. */
val BAR_ROOM = 112.dp

fun Modifier.soft(shape: Shape): Modifier = composed {
    val color = LocalLook.current.shadow
    if (color == Color.Transparent) this else dropShadow(shape, Shadow(radius = 18.dp, color = color, offset = DpOffset(0.dp, 5.dp)))
}

/** Something new comes up a little as it appears. */
fun Modifier.arrive(): Modifier = composed {
    val shown = remember { Animatable(0f) }
    LaunchedEffect(Unit) { shown.animateTo(1f, Motion.slide()) }
    graphicsLayer {
        alpha = (shown.value * 2).coerceAtMost(1f)
        translationY = (1 - shown.value) * 14.dp.toPx()
    }
}

/** Gives way a little under the finger. */
@Composable
fun Modifier.gives(pressed: Boolean): Modifier {
    val scale by animateFloatAsState(if (pressed) 0.94f else 1f, Motion.touch(), label = "press")
    return graphicsLayer { scaleX = scale; scaleY = scale }
}

/** Rows wider than this are hard to follow, so on a tablet they stop here. */
val READING = 640.dp

/** A whole screen: [content], and a [bar] floating at the bottom where the thumb is. */
@Composable
fun Frame(bar: @Composable () -> Unit = { BackDot() }, wide: Boolean = false, content: @Composable ColumnScope.() -> Unit) =
    Box(Modifier.fillMaxSize().systemBarsPadding().imePadding()) {
        Column((if (wide) Modifier else Modifier.widthIn(max = READING)).align(Alignment.TopCenter).fillMaxSize().arrive(), content = content)
        // What scrolls under the bar fades out, so it never tangles with it.
        val behind = MaterialTheme.colorScheme.background
        Box(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(BAR_ROOM)
                .background(Brush.verticalGradient(listOf(behind.copy(alpha = 0f), behind))),
        )
        Box(Modifier.align(Alignment.BottomCenter).widthIn(max = READING).fillMaxWidth().padding(20.dp, 0.dp, 20.dp, 20.dp)) { bar() }
    }

@Composable
fun Title(text: String, detail: String? = null, modifier: Modifier = Modifier) = Column(modifier.padding(24.dp, 32.dp, 24.dp, 18.dp)) {
    Text(text, Modifier.semantics { heading() }, style = TitleText, maxLines = 2, overflow = TextOverflow.Ellipsis)
    if (detail != null) Detail(detail, Modifier.padding(top = 6.dp))
}

@Composable
fun Detail(text: String, modifier: Modifier = Modifier, maxLines: Int = Int.MAX_VALUE) = Text(
    text, modifier, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
    maxLines = maxLines, overflow = TextOverflow.Ellipsis,
)

/** What the rows below it have in common. */
@Composable
fun GroupName(text: String, modifier: Modifier = Modifier) = Text(
    text, modifier.padding(24.dp, 6.dp, 24.dp, 4.dp).semantics { heading() }, fontSize = 14.sp, fontWeight = FontWeight.Medium,
    color = MaterialTheme.colorScheme.onSurfaceVariant,
)

@Composable
fun Hairline(modifier: Modifier = Modifier) =
    Box(modifier.padding(24.dp, 12.dp).fillMaxWidth().height(1.dp).background(MaterialTheme.colorScheme.outlineVariant))

/** A row: when or how big on the left, then what it is. */
@Composable
fun OpenRow(
    meta: String, title: String, detail: String? = null, modifier: Modifier = Modifier, metaWidth: Dp = 64.dp,
    end: @Composable () -> Unit = {},
) = Row(modifier.fillMaxWidth().heightIn(min = 56.dp).padding(24.dp, 11.dp, 12.dp, 11.dp)) {
    Text(
        meta, Modifier.width(metaWidth).padding(end = 8.dp), fontSize = 14.sp, lineHeight = 23.sp, maxLines = 1,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Column(Modifier.weight(1f).padding(end = 12.dp)) {
        Text(title, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (detail != null) Detail(detail, maxLines = 1)
    }
    Box(Modifier.align(Alignment.CenterVertically)) { end() }
}

@Composable
fun Bar(modifier: Modifier = Modifier, content: @Composable RowScope.() -> Unit) = CompositionLocalProvider(
    LocalContentColor provides MaterialTheme.colorScheme.onSurface,
) {
    Row(
        modifier.fillMaxWidth().soft(CircleShape).clip(CircleShape).background(MaterialTheme.colorScheme.surface)
            .heightIn(min = 64.dp).padding(horizontal = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically, content = content,
    )
}

@Composable
fun BarButton(
    glyph: Glyph, label: String, modifier: Modifier = Modifier, enabled: Boolean = true, on: Boolean = false,
    color: Color = LocalContentColor.current, onClick: () -> Unit,
) {
    val press = remember { MutableInteractionSource() }
    val pressed by press.collectIsPressedAsState()
    val shown = if (on) MaterialTheme.colorScheme.primary else color
    Box(
        modifier.size(48.dp).clip(CircleShape).clickable(press, ripple(), enabled, role = Role.Button, onClick = onClick)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) { LineIcon(glyph, modifier = Modifier.gives(pressed), color = if (enabled) shown else shown.copy(alpha = 0.35f)) }
}

/** The main thing to do here: the dot. */
@Composable
fun MainDot(glyph: Glyph, label: String, enabled: Boolean = true, onClick: () -> Unit) {
    val press = remember { MutableInteractionSource() }
    val pressed by press.collectIsPressedAsState()
    Box(
        Modifier.size(48.dp).gives(pressed).clip(CircleShape).background(if (enabled) Ember else MaterialTheme.colorScheme.outlineVariant)
            .clickable(press, ripple(), enabled, role = Role.Button, onClick = onClick).semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) { LineIcon(glyph, color = if (enabled) OnEmber else MaterialTheme.colorScheme.onSurfaceVariant) }
}

/** Words in a bar. */
@Composable
fun BarText(label: String, danger: Boolean = false, enabled: Boolean = true, onClick: () -> Unit) = TextButton(
    onClick, Modifier.heightIn(min = 48.dp), enabled,
    colors = ButtonDefaults.textButtonColors(
        contentColor = if (danger) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
    ),
    contentPadding = PaddingValues(horizontal = 12.dp),
) { Text(label, maxLines = 1) }

@Composable
fun goBack(): () -> Unit {
    val back = LocalOnBackPressedDispatcherOwner.current?.onBackPressedDispatcher
    return { back?.onBackPressed() }
}

@Composable
fun BackButton(label: String = t("Back")) = BarButton(Glyph.BACK, label, onClick = goBack())

/** Only the way back, for screens with nothing else to do. */
@Composable
fun BackDot() = Box(
    Modifier.size(64.dp).soft(CircleShape).clip(CircleShape).background(MaterialTheme.colorScheme.surface),
    contentAlignment = Alignment.Center,
) { BackButton() }

@Composable
fun MainButton(label: String, modifier: Modifier = Modifier, enabled: Boolean = true, onClick: () -> Unit) = Pill(label, Ember, OnEmber, modifier, enabled, onClick)

@Composable
fun PlainButton(label: String, modifier: Modifier = Modifier, enabled: Boolean = true, onClick: () -> Unit) =
    Pill(label, MaterialTheme.colorScheme.surface, MaterialTheme.colorScheme.onSurface, modifier.soft(CircleShape), enabled, onClick)

@Composable
private fun Pill(label: String, color: Color, text: Color, modifier: Modifier, enabled: Boolean, onClick: () -> Unit) {
    val press = remember { MutableInteractionSource() }
    val pressed by press.collectIsPressedAsState()
    Button(
        onClick, modifier.heightIn(min = 52.dp).gives(pressed), enabled, CircleShape,
        ButtonDefaults.buttonColors(
            color, text, MaterialTheme.colorScheme.outlineVariant, MaterialTheme.colorScheme.onSurfaceVariant,
        ),
        elevation = null, interactionSource = press,
    ) { Text(label, fontWeight = FontWeight.SemiBold, maxLines = 1) }
}

/** One choice out of a few: words, with the dot under the chosen one. */
@Composable
fun Choice(label: String, on: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) = Box(
    modifier.heightIn(min = 48.dp).clip(RoundedCornerShape(12.dp)).selectable(on, role = Role.Tab, onClick = onClick).padding(horizontal = 12.dp),
    contentAlignment = Alignment.Center,
) {
    Text(
        label, Modifier.padding(vertical = 10.dp), fontWeight = if (on) FontWeight.SemiBold else FontWeight.Normal, maxLines = 1,
        color = if (on) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
    )
    if (on) Box(Modifier.align(Alignment.BottomCenter).size(6.dp).background(Ember, CircleShape))
}

/** Looks only; the row around it is what is tapped and read out. */
@Composable
fun LineSwitch(on: Boolean) {
    val at by animateFloatAsState(if (on) 1f else 0f, Motion.touch(), label = "switch")
    val ink = MaterialTheme.colorScheme.onSurface
    val behind = MaterialTheme.colorScheme.background
    val off = MaterialTheme.colorScheme.outline
    val ring = LocalLook.current.ring
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    Canvas(Modifier.size(52.dp, 24.dp)) {
        val r = 11.dp.toPx()
        val x = r + (size.width - 2 * r) * if (rtl) 1 - at else at
        drawLine(if (on) ink else off, Offset(0f, center.y), Offset(size.width, center.y), 2.dp.toPx())
        drawCircle(if (on) Ember else ring, r, Offset(x, center.y))
        if (!on) drawCircle(behind, r - 2.dp.toPx(), Offset(x, center.y))
    }
}

/** A line with the dot [at] 0 to 1 of its length. */
@Composable
fun LineProgress(at: Float, modifier: Modifier = Modifier, dot: Dp = 16.dp, color: Color = MaterialTheme.colorScheme.onSurface) {
    val shown by animateFloatAsState(at.coerceIn(0f, 1f), Motion.slide(), label = "line")
    DotLine({ shown }, modifier, dot, color, LocalLook.current.rest)
}

@Composable
private fun DotLine(at: () -> Float, modifier: Modifier, dot: Dp, color: Color, rest: Color) {
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    Canvas(modifier.fillMaxWidth().height(dot)) {
        val r = size.height / 2
        val x = (r + (size.width - 2 * r) * at()).let { if (rtl) size.width - it else it }
        drawLine(rest, Offset(0f, r), Offset(size.width, r), 2.dp.toPx())
        drawLine(color, Offset(if (rtl) size.width else 0f, r), Offset(x, r), 2.dp.toPx())
        drawCircle(Ember, r, Offset(x, r))
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LineSlider(
    value: Float, onChange: (Float) -> Unit, label: String, modifier: Modifier = Modifier,
    range: ClosedFloatingPointRange<Float> = 0f..1f, color: Color = MaterialTheme.colorScheme.onSurface,
    rest: Color = LocalLook.current.rest, onDone: (() -> Unit)? = null,
) {
    val held = remember(range) { SliderState(value, trackRange = range) }
    held.value = value
    Slider(
        held, onChange, modifier.semantics { contentDescription = label }, onValueChangeFinished = onDone,
        thumb = { Box(Modifier.size(22.dp).background(Ember, CircleShape)) },
        track = { state ->
            val span = state.trackRange.endInclusive - state.trackRange.start
            val at = if (span == 0f) 0f else (state.value - state.trackRange.start) / span
            val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
            Canvas(Modifier.fillMaxWidth().height(2.dp)) {
                val x = size.width * if (rtl) 1 - at else at
                drawRect(rest)
                drawLine(color, Offset(if (rtl) size.width else 0f, center.y), Offset(x, center.y), size.height)
            }
        },
    )
}

/** The sky above, the ground below, and the dot on the line between them at [at], 0 to 1. */
@Composable
fun Horizon(at: Float?, modifier: Modifier = Modifier, line: Color? = MaterialTheme.colorScheme.onSurface) {
    val shown by animateFloatAsState((at ?: 0f).coerceIn(0f, 1f), Motion.slide(), label = "horizon")
    val rest = LocalLook.current.rest
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    Canvas(modifier.fillMaxWidth().height(22.dp)) {
        val x = size.width * if (rtl) 1 - shown else shown
        if (line != null) {
            drawLine(rest, Offset(0f, center.y), Offset(size.width, center.y), 2.dp.toPx())
            if (at != null) drawLine(line, Offset(if (rtl) size.width else 0f, center.y), Offset(x, center.y), 2.dp.toPx())
        }
        if (at != null) drawCircle(Ember, 11.dp.toPx(), Offset(x, center.y))
    }
}

/** Typing inside a [Bar] or on a page. */
@Composable
fun PlainField(
    value: String, hint: String, modifier: Modifier = Modifier, onChange: (String) -> Unit,
) {
    // The cursor starts after what is already there, not before it.
    var field by remember { mutableStateOf(TextFieldValue(value, TextRange(value.length))) }
    if (field.text != value) field = TextFieldValue(value, TextRange(value.length))
    PlainField(field, hint, modifier) { next ->
        val typed = next.text != field.text
        field = next
        if (typed) onChange(next.text)
    }
}

@Composable
private fun PlainField(
    value: TextFieldValue, hint: String, modifier: Modifier, onChange: (TextFieldValue) -> Unit,
) = TextField(
    value, onChange, modifier, placeholder = { Text(hint, maxLines = 1, overflow = TextOverflow.Ellipsis) }, singleLine = true,
    shape = RectangleShape,
    colors = TextFieldDefaults.colors(
        focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent,
        focusedContainerColor = Color.Transparent, unfocusedContainerColor = Color.Transparent,
        cursorColor = Ember, focusedPlaceholderColor = MaterialTheme.colorScheme.onSurfaceVariant,
        unfocusedPlaceholderColor = MaterialTheme.colorScheme.onSurfaceVariant,
    ),
)

/** A field on a page: words on a line. With [ready] the keyboard is open from the start. */
@Composable
fun LineField(value: String, hint: String, modifier: Modifier = Modifier, ready: Boolean = false, onChange: (String) -> Unit) {
    val focus = remember { FocusRequester() }
    if (ready) LaunchedEffect(Unit) { focus.requestFocus() }
    Column(modifier.fillMaxWidth().padding(horizontal = 8.dp)) {
        PlainField(value, hint, Modifier.fillMaxWidth().focusRequester(focus), onChange)
        Box(Modifier.padding(horizontal = 16.dp).fillMaxWidth().height(2.dp).background(MaterialTheme.colorScheme.onSurface))
    }
}

/** An app's sign on Plainly's own tile. */
@Composable
fun GlyphTile(glyph: Glyph, size: Dp, modifier: Modifier = Modifier, tile: Color = MaterialTheme.colorScheme.surface) = Box(
    modifier.size(size).soft(Leaf).clip(Leaf).background(tile), contentAlignment = Alignment.Center,
) { LineIcon(glyph, size / 2, color = if (homeLook.oneColour) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface) }

/** The first letters of the first and last name. */
fun initials(name: String): String {
    val words = name.split(Regex("\\s+")).mapNotNull { word -> word.indices.firstOrNull { Character.isLetter(word.codePointAt(it)) }?.let(word::codePointAt) }
    return listOfNotNull(words.firstOrNull(), words.drop(1).lastOrNull()).joinToString("") { String(Character.toChars(it)).uppercase() }.ifEmpty { "?" }
}

/** Someone's sign on home: Android gives their picture only to apps that may read every contact. */
@Composable
fun PersonTile(name: String, size: Dp, modifier: Modifier = Modifier) = Box(
    modifier.size(size).soft(Leaf).clip(Leaf).background(MaterialTheme.colorScheme.surface), contentAlignment = Alignment.Center,
) {
    // Part of the picture, so it doesn't grow with the text size.
    val font = with(LocalDensity.current) { (size * 0.36f).toSp() }
    Text(initials(name), color = MaterialTheme.colorScheme.primary, fontSize = font, lineHeight = font, fontWeight = FontWeight.SemiBold, maxLines = 1)
}

/** A number as large as the screen allows, whatever the phone's width and text size. */
@Composable
fun Huge(text: String, modifier: Modifier = Modifier, color: Color = Color.Unspecified, shadow: androidx.compose.ui.graphics.Shadow? = null) =
    BoxWithConstraints(modifier.fillMaxWidth()) {
        val size = minOf(maxWidth / (text.length * 0.5f), minOf(LocalConfiguration.current.screenHeightDp.dp / 7, 120.dp))
        val font = with(LocalDensity.current) { size.toSp() }
        Text(
            text, Modifier.offset(x = -size * 0.04f), color = color, maxLines = 1, softWrap = false,
            style = NumberText.copy(shadow = shadow, fontSize = font, lineHeight = font, letterSpacing = (-0.055).em),
        )
    }

/** What matters in the sky, what to do on the ground, and the line between them. */
@Composable
fun Skyline(
    at: Float?, bar: @Composable () -> Unit, skyShare: Float = 0.38f, sky: @Composable ColumnScope.() -> Unit, ground: @Composable ColumnScope.() -> Unit,
) = Box(Modifier.fillMaxSize()) {
    Column(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxWidth().weight(skyShare).statusBarsPadding(), content = sky)
        Box(Modifier.fillMaxWidth().weight(1 - skyShare).background(LocalLook.current.ground)) {
            Column(Modifier.fillMaxSize().navigationBarsPadding().padding(top = 24.dp), content = ground)
            Horizon(at, Modifier.offset(y = (-11).dp))
        }
    }
    Box(Modifier.align(Alignment.BottomCenter).navigationBarsPadding().widthIn(max = READING).padding(20.dp)) { bar() }
}
