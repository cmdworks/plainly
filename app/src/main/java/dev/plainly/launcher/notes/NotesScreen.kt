package dev.plainly.launcher.notes

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.unit.dp
import dev.plainly.launcher.ui.*
import java.io.File
import java.text.DateFormat
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Date

@Composable
fun NotesScreen(
    notes: List<Note>,
    photos: File,
    onChange: (List<Note>) -> Unit,
    /** Asks for the fingerprint or screen lock, and runs the action only if it was given. */
    onUnlock: (() -> Unit) -> Unit,
    onShare: (String) -> Unit,
    onPickPhoto: (Long) -> Unit,
    /** The locked note that may be shown now; its owner clears it when the app leaves the screen. */
    unlocked: MutableState<Long?> = remember { mutableStateOf(null) },
    /** Whether a locked note is on screen, to keep it out of the recent apps picture. */
    onSecret: (Boolean) -> Unit = {},
    /** A note asked for from outside, such as from home; [onAsked] says it has been dealt with. */
    asked: Long? = null,
    onAsked: () -> Unit = {},
) {
    var openId by rememberSaveable { mutableStateOf<Long?>(null) }
    var filter by remember { mutableStateOf<NoteFilter>(NoteFilter.All) }
    var moving by remember { mutableStateOf(false) }
    var reminding by remember { mutableStateOf(false) }
    val id = openId
    val saved = notes.firstOrNull { it.id == id }
    val shut = saved?.locked == true && unlocked.value != id
    val secret = saved?.locked == true && !shut
    LaunchedEffect(secret) { onSecret(secret) }
    // Locked again while the app was away.
    LaunchedEffect(shut) { if (shut) openId = null }

    fun open(note: Note) {
        moving = false
        reminding = false
        if (!note.locked) openId = note.id
        else onUnlock { unlocked.value = note.id; openId = note.id }
    }
    LaunchedEffect(asked) {
        if (asked == null) return@LaunchedEffect
        notes.firstOrNull { it.id == asked }?.let(::open)
        onAsked()
    }

    if (id == null || shut) {
        // A folder is gone once its last note is.
        val shown = filter.takeIf { it == NoteFilter.All || notesIn(notes, it).isNotEmpty() } ?: NoteFilter.All
        NoteList(
            notes, shown, onFilter = { filter = it },
            onOpen = ::open,
            onNew = { openId = System.currentTimeMillis() },
        )
        return
    }

    key(id) {
        // Kept while the text is empty, so an undo brings back the folder and the rest too.
        var note by remember { mutableStateOf(saved ?: Note(id, "", 0, folder = (filter as? NoteFilter.Folder)?.name)) }
        if (saved != null) note = saved

        fun change(next: Note) {
            note = next
            val others = notes.filterNot { it.id == id }
            // A note with nothing in it is not kept.
            onChange(if (next.text.isBlank() && next.photos.isEmpty()) others else listOf(next) + others)
        }

        if (note.deleted != null) DeletedNote(
            note, onRestore = { change(note.copy(deleted = null)); openId = null },
            onDelete = { onChange(notes.filterNot { it.id == id }); openId = null }, onBack = { openId = null },
        ) else if (moving) FolderPick(
            folderNames(notes), note.folder, onPick = { change(note.copy(folder = it)); moving = false },
        ) { moving = false }
        else if (reminding) RemindPage(note, onPick = { change(note.copy(remind = it)); reminding = false }) { reminding = false }
        else NoteEditor(
            note, photos,
            onDoc = {
                change(note.copy(text = it.text, bold = it.bold, headings = it.headings, edited = System.currentTimeMillis()))
            },
            onPhoto = { onPickPhoto(id) },
            onRemovePhoto = { change(note.copy(photos = note.photos - it)) },
            menu = listOfNotNull(
                MenuAction(if (note.pinned) t("Unpin") else t("Pin"), glyph = Glyph.PIN) { change(note.copy(pinned = !note.pinned)) },
                // A note with nothing in it is not kept, so there is nothing to remind of.
                MenuAction(t("Remind me"), glyph = Glyph.TIMER) { reminding = true }.takeIf { note.text.isNotBlank() || note.photos.isNotEmpty() },
                MenuAction(t("Move to folder"), glyph = Glyph.FILES) { moving = true },
                if (note.locked) MenuAction(t("Remove lock"), glyph = Glyph.LOCK) { change(note.copy(locked = false)) }
                else MenuAction(t("Lock"), glyph = Glyph.LOCK) { onUnlock { unlocked.value = id; change(note.copy(locked = true)) } },
                MenuAction(t("Share"), glyph = Glyph.SHARE) { onShare(note.text) },
                MenuAction(t("Delete"), danger = true, glyph = Glyph.TRASH) {
                    change(note.copy(deleted = System.currentTimeMillis(), remind = null))
                    openId = null
                },
            ),
            onDone = { openId = null },
        )
    }
}

@Composable
private fun NoteList(
    notes: List<Note>, filter: NoteFilter, onFilter: (NoteFilter) -> Unit, onOpen: (Note) -> Unit, onNew: () -> Unit,
) {
    var query by rememberSaveable { mutableStateOf("") }
    var searching by rememberSaveable { mutableStateOf(false) }
    if (filter != NoteFilter.All) BackHandler { onFilter(NoteFilter.All) }
    if (searching) BackHandler { searching = false; query = "" }
    val folders = folderNames(notes)
    val anyDeleted = notes.any { it.deleted != null }
    val shown = findNotes(notesIn(notes, filter), query)
    val zone = remember { ZoneId.systemDefault() }
    val today = LocalDate.now()
    Frame(
        bar = {
            Bar {
                BackButton()
                if (searching) {
                    val focus = remember { FocusRequester() }
                    LaunchedEffect(Unit) { focus.requestFocus() }
                    PlainField(query, t("Search notes"), Modifier.weight(1f).focusRequester(focus)) { query = it }
                } else {
                    BarButton(Glyph.SEARCH, t("Search notes"), enabled = notes.isNotEmpty()) { searching = true }
                }
                MainDot(Glyph.PLUS, t("New note"), onClick = onNew)
            }
        },
    ) {
        LazyColumn(contentPadding = PaddingValues(bottom = BAR_ROOM)) {
            item(key = "title") {
                val count = notesIn(notes, NoteFilter.All).size
                Title(t("Notes"), if (count == 1) t("1 note") else t("%s notes", count))
                if (folders.isNotEmpty() || anyDeleted) Row(
                    Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(start = 12.dp, end = 12.dp, bottom = 12.dp).selectableGroup(),
                ) {
                    Choice(t("All"), filter == NoteFilter.All) { onFilter(NoteFilter.All) }
                    folders.forEach { name -> Choice(name, filter == NoteFilter.Folder(name)) { onFilter(NoteFilter.Folder(name)) } }
                    if (anyDeleted) Choice(t("Recently deleted"), filter == NoteFilter.Deleted) { onFilter(NoteFilter.Deleted) }
                }
            }
            byAge(shown, today, zone).forEachIndexed { index, (age, group) ->
                item(key = age.name) {
                    if (index > 0) Hairline()
                    GroupName(age.label)
                }
                items(group, key = { it.id }) { note ->
                    val list = note.text.lines().map(::markerOf)
                    val done = list.count { it == CHECKED }
                    val all = done + list.count { it == CHECK }
                    OpenRow(
                        noteTime(note.edited, today, zone), note.title,
                        when {
                            note.locked -> t("Locked")
                            all > 0 -> t("%s of %s done", done, all)
                            else -> note.preview.takeIf { it.isNotEmpty() }
                        },
                        Modifier.clickable { onOpen(note) },
                    ) {
                        if (note.locked) LineIcon(Glyph.LOCK, 20.dp, Modifier.padding(end = 12.dp), MaterialTheme.colorScheme.onSurfaceVariant)
                        else if (all > 0) LineProgress(done.toFloat() / all, Modifier.padding(end = 12.dp).width(44.dp), dot = 10.dp)
                    }
                }
            }
        }
    }
}

/** 10:20 for today, Thu for this week, 3 Dec for the rest. */
private fun noteTime(edited: Long, today: LocalDate, zone: ZoneId): String {
    val at = Instant.ofEpochMilli(edited).atZone(zone)
    val pattern = when {
        at.toLocalDate() == today -> return DateFormat.getTimeInstance(DateFormat.SHORT).format(Date(edited))
        at.toLocalDate().isAfter(today.minusDays(7)) -> "EEE"
        else -> "d MMM"
    }
    return at.format(DateTimeFormatter.ofPattern(pattern))
}

@Composable
private fun FolderPick(folders: List<String>, current: String?, onPick: (String?) -> Unit, onBack: () -> Unit) {
    var name by remember { mutableStateOf("") }
    BackHandler(onBack = onBack)
    Page(t("Move to folder")) {
        PickRow(t("No folder"), current == null) { onPick(null) }
        folders.forEach { PickRow(it, it == current) { onPick(it) } }
        Hairline()
        LineField(name, t("New folder")) { name = it.take(30) }
        MainButton(t("Create"), Modifier.padding(24.dp, 20.dp), enabled = name.isNotBlank()) { onPick(name.trim()) }
    }
}

@Composable
private fun DeletedNote(note: Note, onRestore: () -> Unit, onDelete: () -> Unit, onBack: () -> Unit) {
    var asking by remember { mutableStateOf(false) }
    BackHandler(onBack = onBack)
    Page(
        note.title, t("Deleted notes are removed after %s days.", KEEP_DELETED_DAYS),
        bar = {
            Bar {
                BackButton()
                BarText(t("Restore"), onClick = onRestore)
                BarText(t("Delete forever"), danger = true) { asking = true }
            }
        },
    ) { Text(note.text.substringAfter('\n', ""), Modifier.padding(horizontal = 24.dp)) }
    if (asking) NoticeDialog(Notice(t("This can't be undone."), t("Delete forever"), run = onDelete)) { asking = false }
}
