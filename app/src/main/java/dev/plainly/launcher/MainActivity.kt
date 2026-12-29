package dev.plainly.launcher

import dev.plainly.launcher.habits.mergeHabits
import dev.plainly.launcher.habits.Habits
import android.provider.ContactsContract.CommonDataKinds.Phone
import dev.plainly.launcher.layout.Person
import dev.plainly.launcher.calendar.view
import dev.plainly.launcher.calendar.nextEvent
import dev.plainly.launcher.calendar.loadEvents
import dev.plainly.launcher.calendar.leftToday
import dev.plainly.launcher.calendar.findEvents
import dev.plainly.launcher.calendar.CalendarActivity
import dev.plainly.launcher.calendar.Event
import java.time.LocalDate
import android.text.format.DateUtils
import android.Manifest
import android.app.AlarmManager
import android.app.ActivityOptions
import android.app.SearchManager
import android.app.WallpaperColors
import android.app.WallpaperManager
import android.app.role.RoleManager
import android.appwidget.AppWidgetProviderInfo
import android.os.BatteryManager
import androidx.activity.result.PickVisualMediaRequest
import androidx.lifecycle.lifecycleScope
import dev.plainly.launcher.ui.Glyph
import dev.plainly.launcher.ui.Motion
import dev.plainly.launcher.ui.OnEmber
import dev.plainly.launcher.ui.dayPassed
import dev.plainly.launcher.ui.homeLine
import dev.plainly.launcher.layout.Widget
import dev.plainly.launcher.layout.WidgetKind
import dev.plainly.launcher.widgets.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import android.os.Handler
import android.os.Looper
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.layout.Box
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.Uri
import android.os.Bundle
import android.os.Environment
import android.provider.AlarmClock
import android.provider.MediaStore
import android.provider.Settings
import android.text.format.DateFormat
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.core.content.ContextCompat
import androidx.core.net.toUri
import dev.plainly.launcher.apps.AppEntry
import dev.plainly.launcher.apps.AppRepository
import dev.plainly.launcher.backup.Backup
import dev.plainly.launcher.backup.readBackupFile
import dev.plainly.launcher.backup.writeBackupFile
import dev.plainly.launcher.files.openFile
import dev.plainly.launcher.files.search
import dev.plainly.launcher.gesture.Gesture
import dev.plainly.launcher.notes.NoteFilter
import dev.plainly.launcher.notes.NotesActivity
import dev.plainly.launcher.notes.findNotes
import dev.plainly.launcher.notes.notesIn
import dev.plainly.launcher.search.Found
import dev.plainly.launcher.search.phoneSettings
import dev.plainly.launcher.gesture.GestureAction
import dev.plainly.launcher.clock.Alarms
import dev.plainly.launcher.clock.Nights
import dev.plainly.launcher.clock.World
import dev.plainly.launcher.clock.clockIn
import dev.plainly.launcher.clock.clockTime
import dev.plainly.launcher.clock.untilLabel
import dev.plainly.launcher.timer.TimerActivity
import dev.plainly.launcher.layout.HomeLayout
import dev.plainly.launcher.ui.*
import java.io.File
import java.time.Duration
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import java.util.Date

private const val CONFIGURE_WIDGET = 41

private enum class Screen { WELCOME, HOME, DRAWER, DRAWER_SEARCH, SETTINGS, GESTURES, ACTION, APP_PICK, PERMISSION, LICENCES, HIDDEN, WIDGETS }

/** The name and number that were picked, or null if there is no number. */
internal fun readPerson(context: Context, uri: Uri): Person? = runCatching {
    context.contentResolver.query(uri, arrayOf(Phone.DISPLAY_NAME, Phone.NUMBER), null, null, null)?.use { row ->
        if (!row.moveToFirst()) return@use null
        val number = row.getString(1)?.trim().orEmpty()
        if (number.isEmpty()) null else Person(row.getString(0)?.trim().orEmpty().ifEmpty { number }, number)
    }
}.getOrNull()

private fun Date.day() = toInstant().atZone(ZoneId.systemDefault()).toLocalDate()

class MainActivity : ComponentActivity() {
    private lateinit var repository: AppRepository
    private lateinit var icons: AppIcons
    internal val state get() = (application as PlainlyApp).state

    private var screen by mutableStateOf(Screen.HOME)
    private var now by mutableStateOf(Date())
    /** The gesture being changed, or waiting for its permission. */
    private var editing by mutableStateOf(Gesture.DOUBLE_TAP)
    /** Where the finger holds the drawer, or null when it is free to settle. */
    private var finger by mutableStateOf<Float?>(null)
    private var darkWallpaperText by mutableStateOf(false)
    private val wallpaperColors = WallpaperManager.OnColorsChangedListener { colors, which ->
        if (which and WallpaperManager.FLAG_SYSTEM != 0) readWallpaper(colors)
    }
    private var builtIns by mutableStateOf(emptySet<BuiltIn>())
    private val flashlight by lazy { Flashlight(applicationContext) }

    private val roleRequest = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) {}

    /** Android lets Plainly read only the number that was picked, so it needs no access to the contacts. */
    private val personPicker = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val uri = result.data?.data?.takeIf { result.resultCode == RESULT_OK } ?: return@registerForActivityResult
        val person = readPerson(this, uri)
        if (person == null) notice = Notice(t("That number could not be used."))
        else { state.update(state.layout.addPerson(person)); screen = Screen.HOME }
    }

    private var notice by mutableStateOf<Notice?>(null)

    private var backUpLocked = false
    private val backupTarget = registerForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) {
        if (it != null) writeBackup(it)
    }
    private val backupSource = registerForActivityResult(ActivityResultContracts.OpenDocument()) {
        if (it != null) readBackup(it, repository.apps.value.orEmpty())
    }

    private val appWidgets by lazy { AppWidgets(this) }
    /** Another app's widget that is being allowed or set up. */
    private var pendingWidget = 0
    private var photoFor: String? = null
    private var photoVersion by mutableIntStateOf(0)
    private var battery by mutableStateOf(0 to false)

    private val bindRequest = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        if (it.resultCode == RESULT_OK) setUpWidget(pendingWidget) else dropPendingWidget()
    }
    private val photoPicker = registerForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        val key = photoFor ?: return@registerForActivityResult
        if (uri == null) return@registerForActivityResult
        lifecycleScope.launch {
            val saved = withContext(Dispatchers.IO) { savePhoto(applicationContext, uri, photoFile(applicationContext, key)) }
            if (saved) photoVersion++ else notice = Notice(t("That photo could not be used."))
        }
    }
    private val batteryWatcher = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) = readBattery(intent)
    }

    private var nextAlarm by mutableStateOf<LocalDateTime?>(null)
    /** Today's and tomorrow's. Empty unless Calendar is on and allowed. */
    private var events by mutableStateOf(emptyList<Event>())
    private val calendarAllowed get() = BuiltIn.CALENDAR in builtIns && has(Manifest.permission.READ_CALENDAR)

    /** Read as home appears and when the day changes, never in the background. */
    private fun readEvents() {
        if (!calendarAllowed) { events = emptyList(); return }
        lifecycleScope.launch {
            events = withContext(Dispatchers.IO) {
                val today = LocalDate.now()
                runCatching { loadEvents(this@MainActivity, today, today.plusDays(1), ZoneId.systemDefault()) }.getOrDefault(emptyList())
            }
        }
    }

    private fun readAlarm() {
        nextAlarm = getSystemService(AlarmManager::class.java).nextAlarmClock?.triggerTime
            ?.let { LocalDateTime.ofInstant(Instant.ofEpochMilli(it), ZoneId.systemDefault()) }
    }

    private val clock = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            val before = now
            now = Date()
            if (intent.action != Intent.ACTION_TIME_TICK || now.day() != before.day()) readEvents()
            if (intent.action != Intent.ACTION_TIME_TICK) readAlarm()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        turnOnLargeScreens()
        repository = AppRepository(applicationContext)
        icons = AppIcons(applicationContext)
        repository.onPackageChanged = icons::forget
        // Home's own icons are ready before its first frame.
        repository.warmUp = { apps ->
            val layout = state.layout
            val onHome = layout.dock + layout.pages.firstOrNull().orEmpty()
            val keys = onHome.flatMap { layout.folders[it]?.apps?.take(4) ?: listOf(it) }.toSet()
            icons.preload(apps.filter { it.key in keys })
        }
        screen = if (!state.welcomed) Screen.WELCOME else screenFor(intent)
        repository.start()
        pendingWidget = savedInstanceState?.getInt("pendingWidget") ?: 0
        photoFor = savedInstanceState?.getString("photoFor")
        builtIns = enabledBuiltIns()

        setContent {
            val theme = if (Nights.dark) ThemeMode.DARK else state.theme
            val dark = isDark(theme)
            // Status bar icons must be readable on whatever is behind them.
            val darkBars = if (screen == Screen.HOME && state.wallpaper) !darkWallpaperText else dark
            LaunchedEffect(darkBars) {
                val style = if (darkBars) SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
                else SystemBarStyle.light(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT)
                enableEdgeToEdge(style, style)
            }
            PlainlyTheme(theme) {
                val seeThrough = state.wallpaper && (screen == Screen.HOME || screen == Screen.DRAWER || screen == Screen.DRAWER_SEARCH)
                Surface(
                    Modifier.fillMaxSize(),
                    color = if (seeThrough) androidx.compose.ui.graphics.Color.Transparent
                    else MaterialTheme.colorScheme.background,
                    contentColor = MaterialTheme.colorScheme.onBackground,
                ) {
                    Content()
                    notice?.let { NoticeDialog(it) { notice = null } }
                }
            }
        }
    }

    @Composable
    private fun Content() {
        val loaded by repository.apps.collectAsState()
        val apps = loaded.orEmpty()
        val byKey = remember(apps) { apps.associateBy { it.key } }

        LaunchedEffect(loaded) {
            if (apps.isEmpty()) return@LaunchedEffect
            if (state.needsDefaultDock) {
                state.needsDefaultDock = false
                state.update(defaultDock(apps))
            }
            val onHome = state.layout.run { pages.flatten() + dock + folders.values.flatMap { it.apps } }
            state.update(state.layout.prune(byKey.keys + onHome.filter { it !in byKey && repository.isAway(it) }))
        }
        // Home is the bottom of the stack: Back never leaves it.
        BackHandler {
            screen = when (screen) {
                Screen.GESTURES, Screen.LICENCES, Screen.HIDDEN, Screen.WIDGETS -> Screen.SETTINGS
                Screen.ACTION -> Screen.GESTURES
                Screen.APP_PICK -> Screen.ACTION
                else -> Screen.HOME
            }
        }

        if (screen == Screen.HOME || screen == Screen.DRAWER || screen == Screen.DRAWER_SEARCH) {
            HomeAndDrawer(apps, byKey)
        } else when (screen) {
            Screen.HOME, Screen.DRAWER, Screen.DRAWER_SEARCH -> Unit
            Screen.WELCOME -> WelcomeScreen(onSetDefault = { finishWelcome(); setDefaultHome() }, onSkip = ::finishWelcome)
            Screen.SETTINGS -> SettingsScreen(
                wallpaper = state.wallpaper,
                onBackUp = ::backUp,
                // Older backups are .json, which some file apps don't know by type, so show everything.
                onRestore = { backupSource.launch(arrayOf("*/*")) },
                onWallpaper = state::showWallpaper,
                clock = state.clock,
                onClock = state::showClock,
                onAccent = state::chooseAccent,
                onIconShape = state::chooseIconShape,
                onHome = state::chooseHome,
                onPerson = {
                    runCatching { personPicker.launch(Intent(Intent.ACTION_PICK, Phone.CONTENT_URI)) }
                        .onFailure { notice = Notice(t("This phone has no contacts app.")) }
                },
                apps = BuiltIn.entries.map { it to (it in builtIns) },
                onApp = { app, on ->
                    app.set(this, on)
                    builtIns = enabledBuiltIns()
                    readEvents()
                },
                theme = state.theme,
                onTheme = state::chooseTheme,
                onGestures = { screen = Screen.GESTURES },
                onHidden = { screen = Screen.HIDDEN },
                onWidgets = { screen = Screen.WIDGETS },
                onLicences = { screen = Screen.LICENCES },
                onSetDefault = ::setDefaultHome,
            )
            Screen.LICENCES -> LicencesScreen()
            Screen.HIDDEN -> HiddenScreen(apps, state.hidden, state::hide)
            Screen.WIDGETS -> {
                val providers = remember { appWidgets.providers() }
                WidgetPickScreen(
                    others = providers.map { it.first },
                    onOwn = { placeWidget(Widget(it, wide = it == WidgetKind.CLOCK)) },
                    onOther = { addAppWidget(providers[it].second) },
                )
            }
            Screen.GESTURES -> GesturesScreen(state::action, apps) { editing = it; screen = Screen.ACTION }
            Screen.ACTION -> ActionScreen(
                gesture = editing,
                current = state.action(editing),
                onPick = {
                    state.choose(editing, it)
                    screen = if (it.needsPermission && !Edition.gesturesAllowed) Screen.PERMISSION
                    else Screen.GESTURES
                },
                onPickApp = { screen = Screen.APP_PICK },
            )
            Screen.APP_PICK -> AppPickScreen(apps) {
                state.choose(editing, GestureAction.OpenApp(it.key))
                screen = Screen.GESTURES
            }
            Screen.PERMISSION -> PermissionScreen(
                onAllow = {
                    screen = Screen.HOME
                    runCatching { startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }
                },
                onDecline = { state.choose(editing, GestureAction.None); screen = Screen.HOME },
            )
        }
    }

    /** Home, with the app drawer sliding over it. */
    @Composable
    private fun HomeAndDrawer(apps: List<AppEntry>, byKey: Map<String, AppEntry>) {
        val open = screen != Screen.HOME
        val reveal = remember { Animatable(if (open) 1f else 0f) }
        var height by remember { mutableIntStateOf(1) }
        // Moves only while a finger holds it or until it has settled.
        LaunchedEffect(open, finger) {
            val held = finger
            if (held != null) reveal.snapTo(held)
            else reveal.animateTo(if (open) 1f else 0f, if (open) Motion.open() else Motion.slide())
        }
        val showHome by remember(open) { derivedStateOf { !open || finger != null || reveal.value < 1f } }
        val showDrawer by remember(open) { derivedStateOf { open || finger != null || reveal.value > 0f } }

        Box(Modifier.fillMaxSize().onSizeChanged { height = it.height.coerceAtLeast(1) }) {
            if (showHome) Box(Modifier.graphicsLayer { alpha = 1f - reveal.value }) { Home(byKey) }
            if (showDrawer) Surface(
                Modifier.fillMaxSize().graphicsLayer { translationY = (1f - reveal.value) * size.height },
                color = MaterialTheme.colorScheme.background,
                contentColor = MaterialTheme.colorScheme.onBackground,
            ) {
                DrawerScreen(
                    apps = apps.filterNot { it.key in state.hidden },
                    icons = icons,
                    focusSearch = screen == Screen.DRAWER_SEARCH,
                    onLaunch = { screen = Screen.HOME; repository.launch(it) },
                    onAddToHome = { state.update(state.layout.add(it.key)); screen = Screen.HOME },
                    onAppInfo = repository::showInfo,
                    onUninstall = repository::uninstall,
                    shortcuts = ::shortcutActions,
                    onCall = { open(Intent(Intent.ACTION_DIAL, Uri.fromParts("tel", it, null))) },
                    onWebSearch = ::searchWeb,
                    onFind = ::find,
                    onPull = { dy -> finger = ((finger ?: 1f) - dy / height).coerceIn(0f, 1f) },
                    onPullEnd = { velocity ->
                        if ((finger ?: 1f) < 0.8f || velocity > 1500f) screen = Screen.HOME
                        finger = null
                    },
                )
            }
        }
    }

    @Composable
    private fun Home(byKey: Map<String, AppEntry>) {
        val locale = LocalConfiguration.current.locales[0]
        val timePattern = if (DateFormat.is24HourFormat(this)) "H:mm" else "h:mm"
        val local = LocalDateTime.ofInstant(now.toInstant(), ZoneId.systemDefault())
        HomeScreen(
            layout = state.layout,
            apps = byKey,
            icons = icons,
            date = DateFormat.format(DateFormat.getBestDateTimePattern(locale, "EEEEdMMMM"), now).toString(),
            time = DateFormat.format(timePattern, now).toString(),
            onLaunch = ::launchFrom,
            onLayout = state::update,
            onAppInfo = repository::showInfo,
            onUninstall = repository::uninstall,
            shortcuts = ::shortcutActions,
            onOpenDrawer = { finger = null; screen = Screen.DRAWER },
            onSearch = { finger = null; screen = Screen.DRAWER_SEARCH },
            onPerson = { person, call ->
                val to = Uri.fromParts(if (call) "tel" else "smsto", person.number, null)
                if (!open(Intent(if (call) Intent.ACTION_DIAL else Intent.ACTION_SENDTO, to))) notice = Notice(t("No app on this phone can do that."))
            },
            day = dayPassed(local.toLocalTime()),
            note = remember(now, nextAlarm, state.notes, builtIns, events) {
                val event = nextEvent(events, now.time)?.let { it.title to LocalDateTime.ofInstant(Instant.ofEpochMilli(it.begin), ZoneId.systemDefault()) }
                homeLine(local, nextAlarm, if (BuiltIn.NOTES in builtIns) state.notes else emptyList(), event) {
                    DateFormat.format(timePattern, Date.from(it.atDate(local.toLocalDate()).atZone(ZoneId.systemDefault()).toInstant())).toString()
                }
            },
            onDrawerDrag = { finger = it.takeIf { pulled -> pulled > 0f } },
            onGesture = { perform(it, byKey) },
            onOpenSettings = { screen = Screen.SETTINGS },
            widget = { key, item -> WidgetContent(key, item) },
            widgetActions = { key, item ->
                if (item.kind != WidgetKind.PHOTO) emptyList()
                else listOf(MenuAction(t("Change photo"), glyph = Glyph.PHOTO) { choosePhoto(key) })
            },
            clock = state.clock,
            onWallpaper = if (!state.wallpaper) null else {
                if (darkWallpaperText) OnEmber
                else androidx.compose.ui.graphics.Color.White
            },
        )
    }

    @Composable
    private fun WidgetContent(key: String, item: Widget) {
        val locale = LocalConfiguration.current.locales[0]
        when (item.kind) {
            WidgetKind.CLOCK -> ClockWidget(
                DateFormat.format(if (DateFormat.is24HourFormat(this)) "H:mm" else "h:mm", now).toString(),
                DateFormat.format(DateFormat.getBestDateTimePattern(locale, "EEEdMMM"), now).toString(),
            )
            WidgetKind.WORLD -> WorldWidget(
                remember(now, World.cities(this)) {
                    World.cities(this).take(3).map { it.name to clockIn(this, now.toInstant(), ZoneId.of(it.zone)) }
                },
            )
            WidgetKind.BATTERY -> BatteryWidget(battery.first, battery.second)
            WidgetKind.PHOTO -> PhotoWidget(photoFile(this, key), photoVersion) { choosePhoto(key) }
            WidgetKind.NOTE -> {
                // Home can be seen by anyone holding the phone, so a locked note never shows here.
                val note = if (BuiltIn.NOTES in builtIns) notesIn(state.notes, NoteFilter.All).firstOrNull { !it.locked } else null
                NoteWidget(note) {
                    if (note != null) open(NotesActivity.open(this, note.id))
                    else if (BuiltIn.NOTES !in builtIns) notice = Notice(t("Switch on Notes in Settings first."))
                }
            }
            WidgetKind.ALARM -> {
                val local = LocalDateTime.ofInstant(now.toInstant(), ZoneId.systemDefault())
                val next = nextAlarm?.takeIf { it.isAfter(local) }
                AlarmWidget(
                    next?.let { clockTime(this, it.atZone(ZoneId.systemDefault()).toInstant()) }, next?.let { untilLabel(Duration.between(local, it)) },
                ) {
                    open(
                        if (BuiltIn.TIMER in builtIns) Intent(this, TimerActivity::class.java).putExtra(TimerActivity.TAB, "ALARM")
                        else Intent(AlarmClock.ACTION_SHOW_ALARMS),
                    )
                }
            }
            WidgetKind.CALENDAR -> CalendarWidget(
                remember(events, now) {
                    leftToday(events, now.time, ZoneId.systemDefault())
                        .map { (if (it.allDay) t("All day") else clockTime(this, Instant.ofEpochMilli(it.begin))) to it.title }
                },
                if (calendarAllowed) null else if (BuiltIn.CALENDAR in builtIns) t("Tap to allow the calendar") else t("Switch on Calendar in Settings"),
            ) { if (BuiltIn.CALENDAR in builtIns) open(Intent(this, CalendarActivity::class.java)) }
            WidgetKind.APP -> item.appWidgetId?.let { appWidgets.Widget(it) }
        }
    }

    private fun choosePhoto(key: String) {
        photoFor = key
        photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
    }

    private fun placeWidget(widget: Widget) {
        state.update(state.layout.addWidget(widget))
        // A widget reuses a removed one's number; don't show that one's photo.
        if (widget.kind == WidgetKind.PHOTO) {
            val key = state.layout.widgets.keys.last()
            photoFile(this, key).delete()
        }
        screen = Screen.HOME
    }

    private fun addAppWidget(info: AppWidgetProviderInfo) {
        pendingWidget = appWidgets.allocate()
        if (appWidgets.bind(pendingWidget, info)) setUpWidget(pendingWidget)
        else runCatching { bindRequest.launch(appWidgets.bindRequest(pendingWidget, info)) }
            .onFailure { dropPendingWidget() }
    }

    private fun setUpWidget(id: Int) {
        if (!appWidgets.configure(this, id, CONFIGURE_WIDGET)) finishWidget(id)
    }

    private fun finishWidget(id: Int) {
        val info = appWidgets.info(id) ?: return dropPendingWidget()
        pendingWidget = 0
        val wide = info.minWidth / resources.displayMetrics.density > 200
        placeWidget(Widget(WidgetKind.APP, wide, id))
    }

    private fun dropPendingWidget() {
        pendingWidget = 0
        appWidgets.keepOnly(usedWidgetIds())
    }

    private fun usedWidgetIds() = state.layout.widgets.values.mapNotNull { it.appWidgetId }.toSet()

    /** A widget's own setup screen can only answer this way. */
    @Deprecated("Android offers no other way to open a widget's setup screen")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        if (requestCode != CONFIGURE_WIDGET) {
            @Suppress("DEPRECATION")
            super.onActivityResult(requestCode, resultCode, data)
        } else if (resultCode == RESULT_OK) finishWidget(pendingWidget)
        else dropPendingWidget()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putInt("pendingWidget", pendingWidget)
        outState.putString("photoFor", photoFor)
    }

    private fun readBattery(intent: Intent) {
        val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, 0)
        val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, 100).coerceAtLeast(1)
        battery = level * 100 / scale to (intent.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) != 0)
    }

    private fun shortcutActions(app: AppEntry) = repository.shortcuts(app).map { shortcut ->
        MenuAction(shortcut.shortLabel?.toString().orEmpty()) { screen = Screen.HOME; repository.start(shortcut) }
    }

    /** False if no app on the phone can take it. */
    private fun open(intent: Intent): Boolean =
        runCatching { startActivity(intent) }.isSuccess.also { if (it) screen = Screen.HOME }

    /** Only looks where the person has switched the app on and given it access. */
    private suspend fun find(query: String): List<Found> {
        val notes = if (BuiltIn.NOTES !in builtIns) emptyList() else findNotes(notesIn(state.notes, NoteFilter.All), query).take(4).map { note ->
            Found("note ${note.id}", note.title, if (note.locked) t("Locked note") else t("Note"), Glyph.NOTES) { open(NotesActivity.open(this, note.id)) }
        }
        val settings = phoneSettings(query).map { page ->
            Found("setting ${page.name}", page.name, t("Phone settings"), Glyph.SETTINGS) {
                if (!open(Intent(page.action))) open(Intent(Settings.ACTION_SETTINGS))
            }
        }
        val files = if (BuiltIn.FILES !in builtIns || !Environment.isExternalStorageManager()) emptyList() else withContext(Dispatchers.IO) {
            search(Environment.getExternalStorageDirectory(), query, most = 6, foldersToo = false) { isActive }
        }.map { file ->
            Found("file ${file.path}", file.name, file.parentFile?.name.orEmpty(), Glyph.FILES) {
                val problem = openFile(this, file)
                if (problem == null) screen = Screen.HOME else notice = Notice("$problem.")
            }
        }
        val today = LocalDate.now()
        val events = if (!calendarAllowed) emptyList() else withContext(Dispatchers.IO) {
            val year = runCatching { loadEvents(this@MainActivity, today, today.plusYears(1), ZoneId.systemDefault()) }.getOrDefault(emptyList())
            findEvents(year, query).take(4)
        }.map { event ->
            val day = DateUtils.formatDateTime(
                this, event.begin,
                DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_ABBREV_ALL or if (event.allDay) DateUtils.FORMAT_UTC else DateUtils.FORMAT_SHOW_TIME,
            )
            Found("event ${event.id}", event.title, day, Glyph.CALENDAR) {
                if (!open(event.view())) notice = Notice(t("This phone has no calendar app for that"))
            }
        }
        return notes + events + settings + files
    }

    private fun searchWeb(query: String) {
        if (open(Intent(Intent.ACTION_WEB_SEARCH).putExtra(SearchManager.QUERY, query))) return
        val page = "https://www.google.com/search?q=" + Uri.encode(query)
        if (!open(Intent(Intent.ACTION_VIEW, page.toUri()))) notice = Notice(t("No app can search the web."))
    }

    /** The app grows out of the icon that was tapped. */
    private fun launchFrom(app: AppEntry, icon: androidx.compose.ui.geometry.Rect?) {
        if (icon == null) return repository.launch(app)
        val from = android.graphics.Rect(icon.left.toInt(), icon.top.toInt(), icon.right.toInt(), icon.bottom.toInt())
        val options = ActivityOptions.makeClipRevealAnimation(
            window.decorView, from.left, from.top, from.width(), from.height(),
        )
        repository.launch(app, from, options.toBundle())
    }

    private fun readWallpaper(colors: WallpaperColors?) {
        darkWallpaperText = colors != null && darkTextOn(colors.primaryColor.toArgb())
    }

    /** Locked notes would be readable in the file, so that is asked every time. */
    private fun backUp() {
        fun start(withLocked: Boolean) {
            backUpLocked = withLocked
            backupTarget.launch("plainly-backup.zip")
        }
        if (state.notes.none { it.locked && it.deleted == null }) return start(false)
        notice = Notice(
            t("Include your locked notes? The backup file is not encrypted, so anyone with the file could read them."),
            t("Include"), other = t("Leave out"), runOther = { start(false) },
        ) { start(true) }
    }

    internal fun writeBackup(to: Uri) {
        val backup = state.snapshot(builtIns, backUpLocked)
            .copy(alarms = Alarms.list(this), bedtime = Nights.bedtime(this), cities = World.cities(this), habits = Habits.list(this))
        lifecycleScope.launch {
            val saved = withContext(Dispatchers.IO) {
                runCatching {
                    contentResolver.openOutputStream(to, "wt")!!.use { writeBackupFile(it, backup, state.notePhotos) }
                }.isSuccess
            }
            notice = Notice(if (saved) t("Backup saved.") else t("The backup could not be saved."))
        }
    }

    internal fun readBackup(from: Uri, apps: List<AppEntry>) {
        val staged = File(cacheDir, "restore")
        lifecycleScope.launch {
            val read = withContext(Dispatchers.IO) {
                runCatching { contentResolver.openInputStream(from)!!.use { readBackupFile(it, staged) } }.getOrNull()
            }
            notice = when (read) {
                null -> Notice(t("That file could not be opened."))
                Backup.Read.NotABackup -> Notice(t("That isn't a Plainly backup."))
                Backup.Read.TooNew -> Notice(t("That backup was made by a newer Plainly. Update the app first."))
                is Backup.Read.Ok ->
                    // Without the app list everything would look uninstalled.
                    if (apps.isEmpty()) Notice(t("Your apps are still loading. Try again in a moment."))
                    else Notice(
                        t("Replace your home screen and settings? Notes in the backup are added to yours."), t("Restore"),
                    ) { restore(read.backup, apps, staged) }
            }
        }
    }

    private fun restore(backup: Backup, apps: List<AppEntry>, photos: File) {
        val wanted = BuiltIn.entries.filter { it.name in backup.builtIns }
        BuiltIn.entries.forEach { it.set(this, it in wanted) }
        builtIns = enabledBuiltIns()
        val builtInKeys = BuiltIn.entries.map { it.key(this) }.toSet()
        val installed = apps.map { it.key }.filterNot { it in builtInKeys } + wanted.map { it.key(this) }
        state.restore(backup, installed.toSet(), photos)
        // A backup from before the Clock has none, and must not remove what is here.
        if (backup.alarms.isNotEmpty()) Alarms.set(this, backup.alarms.map { it.copy(snoozed = null, skipped = null) })
        if (backup.cities.isNotEmpty()) World.set(this, backup.cities)
        if (backup.habits.isNotEmpty()) Habits.set(this, mergeHabits(Habits.list(this), backup.habits))
        backup.bedtime?.let { Nights.set(this, it) }
    }

    private fun perform(gesture: Gesture, apps: Map<String, AppEntry>) {
        val action = state.action(gesture)
        if (action.needsPermission && !Edition.gesturesAllowed) {
            editing = gesture
            screen = Screen.PERMISSION
            return
        }
        when (action) {
            GestureAction.None -> Unit
            GestureAction.Search -> screen = Screen.DRAWER_SEARCH
            GestureAction.Drawer -> screen = Screen.DRAWER
            GestureAction.Flashlight -> flashlight.toggle()
            GestureAction.Lock -> Edition.lock()
            GestureAction.Notifications -> Edition.notifications()
            is GestureAction.OpenApp -> apps[action.key]?.let { repository.launch(it) }
        }
    }

    /** Phone, messages, browser and camera in the dock, for whichever of them exist. */
    private fun defaultDock(apps: List<AppEntry>): HomeLayout {
        val wanted = listOf(
            Intent(Intent.ACTION_DIAL),
            Intent(Intent.ACTION_SENDTO, "smsto:".toUri()),
            Intent(Intent.ACTION_VIEW, "https://".toUri()),
            Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA),
        )
        return wanted.mapNotNull { intent ->
            val name = packageManager.resolveActivity(intent, 0)?.activityInfo?.packageName
            apps.firstOrNull { it.packageName == name && it.user == null }
        }.distinct().foldIndexed(state.layout) { i, l, app -> l.moveToDock(app.key, i) }
    }

    private fun enabledBuiltIns() = BuiltIn.entries.filter { it.isOn(this) }.toSet()

    private fun screenFor(intent: Intent) =
        if (intent.hasCategory(Intent.CATEGORY_LAUNCHER)) Screen.SETTINGS else Screen.HOME

    private fun finishWelcome() {
        state.welcomed = true
        screen = Screen.HOME
    }

    private fun setDefaultHome() {
        val roles = getSystemService(RoleManager::class.java)
        if (roles.isRoleAvailable(RoleManager.ROLE_HOME) && !roles.isRoleHeld(RoleManager.ROLE_HOME)) {
            roleRequest.launch(roles.createRequestRoleIntent(RoleManager.ROLE_HOME))
        } else {
            runCatching { startActivity(Intent(Settings.ACTION_HOME_SETTINGS)) }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (screen != Screen.WELCOME) screen = screenFor(intent)
    }

    override fun onStart() {
        super.onStart()
        now = Date()
        readAlarm()
        readEvents()
        Nights.look(this)
        // Ticks once a minute, and only while the launcher is on screen.
        val filter = IntentFilter(Intent.ACTION_TIME_TICK).apply {
            addAction(Intent.ACTION_TIME_CHANGED)
            addAction(Intent.ACTION_TIMEZONE_CHANGED)
            addAction(AlarmManager.ACTION_NEXT_ALARM_CLOCK_CHANGED)
        }
        ContextCompat.registerReceiver(this, clock, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
        flashlight.start()
        appWidgets.start()
        if (pendingWidget == 0) appWidgets.keepOnly(usedWidgetIds())
        ContextCompat.registerReceiver(
            this, batteryWatcher, IntentFilter(Intent.ACTION_BATTERY_CHANGED), ContextCompat.RECEIVER_NOT_EXPORTED,
        )?.let(::readBattery)
        val wallpapers = getSystemService(WallpaperManager::class.java)
        wallpapers.addOnColorsChangedListener(wallpaperColors, Handler(Looper.getMainLooper()))
        readWallpaper(wallpapers.getWallpaperColors(WallpaperManager.FLAG_SYSTEM))
    }

    override fun onStop() {
        unregisterReceiver(clock)
        flashlight.stop()
        appWidgets.stop()
        unregisterReceiver(batteryWatcher)
        getSystemService(WallpaperManager::class.java).removeOnColorsChangedListener(wallpaperColors)
        finger = null
        super.onStop()
    }

    override fun onDestroy() {
        repository.stop()
        super.onDestroy()
    }
}
