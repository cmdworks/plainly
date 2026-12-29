package dev.plainly.launcher.notes

import dev.plainly.launcher.ui.t
import dev.plainly.launcher.ui.BAR_ROOM
import dev.plainly.launcher.ui.Bar
import dev.plainly.launcher.ui.BarButton
import dev.plainly.launcher.ui.Detail
import dev.plainly.launcher.ui.Ember
import dev.plainly.launcher.ui.Frame
import dev.plainly.launcher.ui.Glyph
import dev.plainly.launcher.ui.Heading
import dev.plainly.launcher.ui.MainDot
import android.text.format.DateUtils
import androidx.compose.ui.unit.em
import android.graphics.BitmapFactory
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.plainly.launcher.ui.AppMenu
import dev.plainly.launcher.ui.MenuAction
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/** The first line as the title, headings, bold, and ticked items struck through. */
private fun styled(doc: Doc, dim: Color, ink: Color) = AnnotatedString.Builder(doc.text).apply {
    addStyle(SpanStyle(fontFamily = Heading, fontSize = 34.sp, fontWeight = FontWeight.Medium, letterSpacing = (-0.03).em), 0, doc.lineEnd(0))
    doc.headings.filter { it > 0 }.forEach {
        addStyle(SpanStyle(fontFamily = Heading, fontSize = 23.sp, fontWeight = FontWeight.SemiBold), it, doc.lineEnd(it))
    }
    doc.bold.forEach { addStyle(SpanStyle(fontWeight = FontWeight.Bold), it.start, it.end) }
    var line = 0
    while (line < doc.text.length) {
        val end = doc.lineEnd(line)
        val marker = markerOf(doc.text.substring(line, end))
        if (marker != null) addStyle(
            SpanStyle(
                // The ticked circle is the dot.
                color = if (marker == CHECKED) Ember else if (marker == BULLET) ink else dim,
                fontSize = if (marker == BULLET) TextUnit.Unspecified else 24.sp,
            ), line, line + 1,
        )
        if (marker == CHECKED) addStyle(
            SpanStyle(color = dim, textDecoration = TextDecoration.LineThrough), line + marker.length, end,
        )
        line = end + 1
    }
}.toAnnotatedString()

@Composable
internal fun NoteEditor(
    note: Note,
    photos: File,
    onDoc: (Doc) -> Unit,
    onPhoto: () -> Unit,
    onRemovePhoto: (String) -> Unit,
    menu: List<MenuAction>,
    onDone: () -> Unit,
) {
    var doc by remember { mutableStateOf(note.doc) }
    var selection by remember { mutableStateOf(TextRange(note.text.length)) }
    var composition by remember { mutableStateOf<TextRange?>(null) }
    var bold by remember { mutableStateOf(false) }
    val history = remember { UndoHistory() }
    var layout by remember { mutableStateOf<TextLayoutResult?>(null) }
    var menuOpen by remember { mutableStateOf(false) }
    var viewing by remember { mutableStateOf<String?>(null) }
    val focus = remember { FocusRequester() }
    // A new note is ready to type into; an old one is for reading first.
    LaunchedEffect(Unit) { if (note.text.isEmpty() && note.photos.isEmpty()) focus.requestFocus() }

    // The tap handler outlives a redraw; it must not save through an old one.
    val save by rememberUpdatedState(onDoc)
    fun now() = Edit(doc, selection.start, selection.end)
    fun show(edit: Edit) {
        composition = null
        selection = TextRange(edit.start, edit.end)
        if (edit.doc != doc) {
            doc = edit.doc
            save(edit.doc)
        }
    }
    fun press(edit: Edit) {
        if (edit.doc != doc) history.record(now(), System.currentTimeMillis(), typing = false)
        show(edit)
    }

    viewing?.let { name ->
        PhotoPage(File(photos, name), onRemove = { viewing = null; onRemovePhoto(name) }) { viewing = null }
        return
    }
    BackHandler(onBack = onDone)
    val color = MaterialTheme.colorScheme.onBackground
    val dim = MaterialTheme.colorScheme.onSurfaceVariant
    val start = selection.min
    val end = selection.max
    Frame(
        bar = {
            Bar {
                BarButton(Glyph.TYPE, t("Heading"), on = doc.lineStart(start) in doc.headings) { press(now().copy(doc = doc.toggleHeading(start, end))) }
                BarButton(Glyph.BOLD, t("Bold"), on = bold || (end > start && doc.isBold(start))) {
                    if (start == end) bold = !bold else press(now().copy(doc = doc.toggleBold(start, end)))
                }
                BarButton(Glyph.BULLETS, t("Bullet list")) { press(doc.toggleList(BULLET, start, end)) }
                BarButton(Glyph.CHECKLIST, t("Checklist")) { press(doc.toggleList(CHECK, start, end)) }
                BarButton(Glyph.PHOTO, t("Add photo"), onClick = onPhoto)
                MainDot(Glyph.CHECK, t("Done"), onClick = onDone)
            }
        },
    ) {
        Row(Modifier.fillMaxWidth().padding(start = 24.dp, end = 12.dp, top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Detail(
                if (note.remind != null) t("Reminder: %s", remindTime(note.remind)) else if (note.edited == 0L) t("New note") else DateUtils.getRelativeTimeSpanString(note.edited).toString(),
                Modifier.weight(1f), maxLines = 1,
            )
            BarButton(Glyph.UNDO, t("Undo")) { history.undo(now())?.let(::show) }
            BarButton(Glyph.REDO, t("Redo")) { history.redo(now())?.let(::show) }
            Box {
                BarButton(Glyph.MORE, t("More")) { menuOpen = true }
                AppMenu(menuOpen, menu) { menuOpen = false }
            }
        }
        Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp)) {
            @Suppress("DEPRECATION") // The newer field can't yet style its text without changing it.
            BasicTextField(
                value = TextFieldValue(doc.text, selection, composition),
                onValueChange = { value ->
                    if (value.text == doc.text) {
                        if (value.selection != selection && value.selection.collapsed) {
                            bold = value.selection.start > 0 && doc.isBold(value.selection.start - 1)
                        }
                        selection = value.selection
                        composition = value.composition
                    } else {
                        val edit = doc.typed(value.text, value.selection.end, bold)
                        history.record(now(), System.currentTimeMillis())
                        show(edit)
                        // The keyboard may go on with its word, unless a list marker changed the text under it.
                        if (edit.doc.text == value.text) composition = value.composition
                    }
                },
                visualTransformation = remember(dim, color, doc) {
                    VisualTransformation { TransformedText(styled(doc, dim, color), OffsetMapping.Identity) }
                },
                onTextLayout = { layout = it },
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                textStyle = MaterialTheme.typography.bodyLarge.copy(color, 18.sp, lineHeight = TextUnit.Unspecified), cursorBrush = SolidColor(Ember),
                modifier = Modifier.fillMaxWidth().heightIn(min = 240.dp).focusRequester(focus)
                    .semantics {
                        contentDescription = t("Note text")
                        customActions = listOf(
                            CustomAccessibilityAction(t("Tick this item")) {
                                press(now().copy(doc = doc.tick(selection.start)))
                                true
                            },
                        )
                    }
                    // A tap on an item's circle ticks it, before the field sees the finger lift.
                    .pointerInput(Unit) {
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                            val line = layout?.let { circleAt(it, doc, down.position, 10.dp.toPx()) }
                                ?: return@awaitEachGesture
                            while (true) {
                                val change = awaitPointerEvent(PointerEventPass.Initial).changes
                                    .firstOrNull { it.id == down.id } ?: return@awaitEachGesture
                                if ((change.position - down.position).getDistance() > viewConfiguration.touchSlop) {
                                    return@awaitEachGesture
                                }
                                if (!change.pressed) {
                                    change.consume()
                                    press(now().copy(doc = doc.tick(line)))
                                    return@awaitEachGesture
                                }
                            }
                        }
                    },
            )
            note.photos.forEach { name -> NotePhoto(File(photos, name)) { viewing = name } }
            Spacer(Modifier.height(BAR_ROOM))
        }
    }
}

/** The line whose circle is under [at], if any. */
private fun circleAt(layout: TextLayoutResult, doc: Doc, at: Offset, slack: Float): Int? {
    if (layout.layoutInput.text.text != doc.text || at.y > layout.size.height) return null
    val line = doc.lineStart(layout.getOffsetForPosition(at))
    val marker = markerOf(doc.text.substring(line))
    if (marker != CHECK && marker != CHECKED) return null
    val box = layout.getBoundingBox(line)
    return line.takeIf { at.x <= box.right + slack && at.y in box.top - slack..box.bottom + slack }
}

@Composable
private fun photo(file: File, sample: Int) = produceState<androidx.compose.ui.graphics.ImageBitmap?>(null, file) {
    value = withContext(Dispatchers.IO) {
        BitmapFactory.decodeFile(file.path, BitmapFactory.Options().apply { inSampleSize = sample })?.asImageBitmap()
    }
}

@Composable
private fun NotePhoto(file: File, onOpen: () -> Unit) {
    val image by photo(file, sample = 2)
    val shape = Modifier.fillMaxWidth().padding(top = 12.dp).clip(RoundedCornerShape(20.dp, 20.dp, 8.dp, 20.dp))
        .clickable(onClickLabel = t("Open photo"), onClick = onOpen)
    val shown = image
    if (shown != null) Image(shown, t("Photo in note"), shape, contentScale = ContentScale.FillWidth)
    else Box(shape.height(120.dp).background(MaterialTheme.colorScheme.outlineVariant))
}

@Composable
private fun PhotoPage(file: File, onRemove: () -> Unit, onClose: () -> Unit) {
    BackHandler(onBack = onClose)
    val image by photo(file, sample = 1)
    Box(Modifier.fillMaxSize().background(Color.Black)) {
        image?.let { Image(it, t("Photo in note"), Modifier.fillMaxSize(), contentScale = ContentScale.Fit) }
        Row(Modifier.fillMaxWidth().systemBarsPadding().padding(8.dp), horizontalArrangement = Arrangement.SpaceBetween) {
            BarButton(Glyph.BACK, t("Back"), color = Color.White, onClick = onClose)
            BarButton(Glyph.TRASH, t("Remove"), color = Color.White, onClick = onRemove)
        }
    }
}
