package dev.plainly.launcher.files

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import dev.plainly.launcher.ui.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.DateFormat
import java.util.Date

/** The phone's storage, or a memory card. */
data class Place(val name: String, val folder: File)

private class Carrying(val files: List<File>, val move: Boolean)

@Composable
fun FilesScreen(
    places: List<Place>, onOpen: (File) -> Unit, onShare: (List<File>) -> Unit,
    /** Files made, changed or gone, so the Gallery and others hear of it. */
    onChanged: (List<File>) -> Unit, onExit: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    var path by rememberSaveable { mutableStateOf(places.first().folder.path) }
    val place = places.firstOrNull { path == it.folder.path || path.startsWith(it.folder.path + "/") } ?: places.first()
    val folder = File(path)
    val atTop = path == place.folder.path
    var sort by rememberSaveable { mutableStateOf(SortBy.NAME) }
    var version by remember { mutableIntStateOf(0) }
    var picked by remember { mutableStateOf(emptySet<File>()) }
    var carrying by remember { mutableStateOf<Carrying?>(null) }
    var naming by remember { mutableStateOf<Naming?>(null) }
    var notice by remember { mutableStateOf<Notice?>(null) }
    var searching by rememberSaveable { mutableStateOf(false) }
    var query by rememberSaveable { mutableStateOf("") }
    var storage by rememberSaveable { mutableStateOf(false) }
    var job by remember { mutableStateOf<Job?>(null) }
    var doing by remember { mutableStateOf("") }

    fun work(label: String, touched: List<File>, run: (() -> Boolean) -> Unit) {
        if (job != null) return
        doing = label
        picked = emptySet()
        // Remembered before it starts: quick work could otherwise be done before it is known as running.
        val next = scope.launch(start = CoroutineStart.LAZY) {
            try {
                withContext(Dispatchers.IO) { run { isActive } }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // Our own messages are whole sentences; Java's are not meant for people.
                if (e !is Stopped) notice = Notice(e.message?.takeIf { it.endsWith(".") } ?: t("That didn't work. Some items may not have been changed."))
            } finally {
                job = null
                version++
                onChanged(touched)
            }
        }
        job = next
        next.start()
    }
    // Another app may have changed something meanwhile.
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { version++ }
    fun go(to: File) { path = to.path; picked = emptySet() }

    notice?.let { NoticeDialog(it) { notice = null } }
    naming?.let { asked ->
        var name by remember(asked) { mutableStateOf(asked.start) }
        BackHandler { naming = null }
        Page(asked.title) {
            LineField(name, t("Name"), ready = true) { name = it }
            MainButton(t("Save"), Modifier.padding(24.dp, 20.dp), enabled = validName(name.trim())) { naming = null; asked.use(name.trim()) }
        }
        return
    }
    if (storage) {
        StoragePage(place, onOpen = { storage = false; go(it.parentFile!!) }) { storage = false }
        return
    }

    BackHandler {
        when {
            picked.isNotEmpty() -> picked = emptySet()
            searching -> { searching = false; query = "" }
            !atTop -> folder.parentFile?.let(::go)
            carrying != null -> carrying = null
            else -> onExit()
        }
    }

    /** Null while loading; a null list means Android refuses. */
    val listing by produceState<Pair<String, List<File>?>?>(null, path, sort, version, query) {
        if (query.isNotBlank()) delay(250)
        value = path to withContext(Dispatchers.IO) {
            if (query.isBlank()) listFolder(folder, sort) else search(folder, query) { isActive }
        }
    }
    val shown = listing?.takeIf { it.first == path }
    val colors = MaterialTheme.colorScheme
    val files = shown?.second
    val load = carrying
    var menu by remember { mutableStateOf(false) }

    Frame(
        bar = {
            when {
                job != null -> Bar {
                    Text("$doing…", Modifier.weight(1f).padding(start = 16.dp), maxLines = 1)
                    BarText(t("Stop")) { job?.cancel() }
                }
                picked.isNotEmpty() -> Bar {
                    val chosen = picked.toList()
                    var more by remember { mutableStateOf(false) }
                    fun carry(move: Boolean) { carrying = Carrying(chosen, move); picked = emptySet(); searching = false; query = "" }
                    BarButton(Glyph.CLOSE, t("Cancel")) { picked = emptySet() }
                    BarButton(Glyph.COPY, t("Copy")) { carry(false) }
                    BarButton(Glyph.MOVE, t("Move")) { carry(true) }
                    BarButton(Glyph.TRASH, t("Delete"), color = colors.error) {
                        val what = if (chosen.size == 1) "“${chosen.single().name}”" else t("%s items", chosen.size)
                        notice = Notice(t("Delete %s? This can't be undone.", what), t("Delete forever")) {
                            work(t("Deleting"), chosen) { deleteAll(chosen, it) }
                        }
                    }
                    Box {
                        BarButton(Glyph.MORE, t("More")) { more = true }
                        AppMenu(
                            more,
                            listOfNotNull(
                                MenuAction(t("Share"), glyph = Glyph.SHARE) { onShare(chosen); picked = emptySet() }.takeIf { chosen.none(File::isDirectory) },
                                chosen.singleOrNull()?.let { file ->
                                    MenuAction(t("Rename"), glyph = Glyph.TYPE) {
                                        naming = Naming(t("Rename"), file.name) { name ->
                                            work(t("Renaming"), listOf(file, File(file.parentFile, name))) { rename(file, name) }
                                        }
                                    }
                                },
                                MenuAction(t("Zip"), glyph = Glyph.FILES) {
                                    val name = chosen.singleOrNull()?.nameWithoutExtension ?: folder.name.ifEmpty { t("Files") }
                                    val to = chosen.first().parentFile!!
                                    work(t("Zipping"), listOf(to)) { zipInto(chosen, to, name, it) }
                                },
                            ),
                        ) { more = false }
                    }
                }
                load != null -> Bar {
                    BarButton(Glyph.CLOSE, t("Cancel")) { carrying = null }
                    Text(if (load.files.size == 1) load.files.single().name else t("%s items", load.files.size), Modifier.weight(1f).padding(horizontal = 4.dp), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    MainButton(if (load.move) t("Move here") else t("Copy here"), enabled = files != null && query.isBlank()) {
                        carrying = null
                        val to = folder
                        work(if (load.move) t("Moving") else t("Copying"), load.files + load.files.map { File(to, it.name) }) {
                            if (load.move) moveInto(load.files, to, it) else copyInto(load.files, to, it)
                        }
                    }
                }
                else -> Bar {
                    BackButton()
                    if (searching) {
                        val focus = remember { FocusRequester() }
                        LaunchedEffect(Unit) { focus.requestFocus() }
                        PlainField(query, t("Search in %s", if (atTop) place.name else folder.name), Modifier.weight(1f).focusRequester(focus)) { query = it }
                        BarButton(Glyph.CLOSE, t("Close")) { searching = false; query = "" }
                    } else {
                        BarButton(Glyph.SEARCH, t("Search")) { searching = true }
                        Box {
                            BarButton(Glyph.MORE, t("More")) { menu = true }
                            AppMenu(
                                menu,
                                SortBy.entries.map { MenuAction(it.label, glyph = if (it == sort) Glyph.CHECK else Glyph.BULLETS) { sort = it } } +
                                    places.filter { places.size > 1 && it != place }.map { MenuAction(t("Go to %s", it.name), glyph = Glyph.FILES) { go(it.folder) } } +
                                    MenuAction(t("What's using storage"), glyph = Glyph.INFO) { storage = true },
                            ) { menu = false }
                        }
                        MainDot(Glyph.PLUS, t("New folder")) {
                            naming = Naming(t("New folder"), "") { name -> work(t("Making the folder"), listOf(File(folder, name))) { newFolder(folder, name) } }
                        }
                    }
                }
            }
        },
    ) {
        Title(
            if (picked.isNotEmpty()) t("%s selected", picked.size) else if (atTop) place.name else folder.name,
            if (atTop) null else folder.parentFile?.path?.removePrefix(place.folder.path)?.trim('/')?.ifEmpty { place.name },
        )
        if (atTop && picked.isEmpty() && !searching) StorageLine(place)
        when {
            shown == null -> Unit
            files == null -> Empty(t("Android doesn't let apps look in this folder."))
            files.isEmpty() -> Empty(if (query.isBlank()) t("This folder is empty") else t("Nothing found"))
            else -> LazyColumn(
                Modifier.fillMaxSize(), key(path) { rememberLazyListState() }, contentPadding = PaddingValues(bottom = BAR_ROOM),
            ) {
                items(files, key = { it.path }) { file ->
                    FileRow(file, version, file in picked, detail = file.parentFile?.name.takeIf { query.isNotBlank() }, onHold = {
                        if (carrying == null && job == null) picked = if (file in picked) picked - file else picked + file
                    }) {
                        when {
                            picked.isNotEmpty() -> picked = if (file in picked) picked - file else picked + file
                            file.isDirectory -> { searching = false; query = ""; go(file) }
                            file.extension.equals("zip", ignoreCase = true) && job == null -> notice = Notice(t("Unzip “%s” into a new folder here?", file.name), t("Unzip")) {
                                work(t("Unzipping"), listOf(file.parentFile!!)) { unzip(file, it) }
                            }
                            else -> onOpen(file)
                        }
                    }
                }
            }
        }
    }
}

/** How full the phone is. */
@Composable
private fun StorageLine(place: Place) {
    val total = remember(place) { place.folder.totalSpace }
    val free = remember(place) { place.folder.usableSpace }
    if (total <= 0) return
    Column(Modifier.padding(24.dp, 0.dp, 24.dp, 16.dp)) {
        Detail(t("%s free of %s", sizeLabel(free), sizeLabel(total)), Modifier.padding(bottom = 8.dp))
        LineProgress((total - free).toFloat() / total)
    }
}

@Composable
private fun FileRow(file: File, version: Int, picked: Boolean, detail: String?, onHold: () -> Unit, onClick: () -> Unit) {
    val row = remember(file, version) { file.isDirectory.let { RowInfo(file.name, it, if (it) 0 else file.length(), file.lastModified()) } }
    ItemRow(row, picked, detail, onHold, onClick)
}

@Composable
private fun StoragePage(place: Place, onOpen: (File) -> Unit, onClose: () -> Unit) {
    BackHandler(onBack = onClose)
    val use by produceState<Usage?>(null) { value = withContext(Dispatchers.IO) { runCatching { usage(place.folder) { isActive } }.getOrNull() } }
    Page(t("Storage")) {
        StorageLine(place)
        val found = use
        if (found == null) Detail(t("Looking…"), Modifier.padding(horizontal = 24.dp))
        else {
            Group(t("Your files. Apps and Android use the rest")) {
                found.kinds.forEach { (kind, size) -> OpenRow(sizeLabel(size), t(kind), metaWidth = 80.dp) }
            }
            Hairline()
            Group(t("Largest files")) {
                found.largest.forEach { file -> OpenRow(sizeLabel(file.length()), file.name, metaWidth = 80.dp, modifier = Modifier.clickable { onOpen(file) }) }
            }
        }
    }
}
