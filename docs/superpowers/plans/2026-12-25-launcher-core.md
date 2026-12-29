# Launcher core Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** An installable APK that works as a minimal, iOS-inspired home screen: home, dock, app drawer with A to Z list, search, settings.

**Architecture:** One Android app. Pure Kotlin logic (app list, search, layout, gesture rules) is kept apart from Compose screens so it can be unit tested without a device. Android is reached only through two small repositories.

**Tech Stack:** Kotlin, Jetpack Compose (BOM 2026.12.00), Android Gradle plugin 9.5.3, Gradle 9.6.0, kotlinx.serialization, JUnit 4.

**Spec:** `docs/superpowers/specs/2026-12-25-minimal-launcher-design.md`. Screens: https://claude.ai/artifact/1G2L5xZ9qFhh4xqDMVgkDw

## Roadmap

Each plan ends with an APK you can install. Plans 2 to 5 are written when the one before works.

| Plan | Contents |
|---|---|
| **1 (this one)** | Home, dock, drawer, search, settings |
| 2 | Gestures (side swipe, double tap), folders, app shortcuts, hidden apps, icons and grid, backup |
| 3 | Widgets: other apps' widgets, plus clock, battery and photo |
| 4 | Calculator, with its on/off switch |
| 5 | Gallery, with its on/off switch |

## Global Constraints

- Android 11 and later: `minSdk = 30`, `compileSdk = 37`, `targetSdk = 37`.
- Application id `dev.plainly.launcher`.
- No `INTERNET` permission. No services, scheduled jobs, alarms, wake locks or polling.
- Do not request `QUERY_ALL_PACKAGES`; use `LauncherApps` and a `<queries>` entry for `MAIN`/`LAUNCHER`.
- Android system gestures are never blocked: no gesture exclusion rectangles.
- Dark theme background is `#000000`; light is `#F2F3F5`; default accent `#2563D9`.
- Touch targets at least 48 dp.
- No Apple icons, fonts, wallpapers or names.

## Review Focus

1. An app on home is uninstalled or disabled: it disappears, no crash, no empty hole (Task 3).
2. One package has two launcher entries: both are listed and stored separately (Tasks 2, 3).
3. App names starting with a digit, symbol or non-Latin letter: grouped under `#` (Task 2).
4. Layout file is missing, truncated or from a newer version: default layout, bad file kept aside (Task 3).
5. A swipe starting at a screen edge or bottom inset: the launcher does nothing (Task 5).

## Files

```
settings.gradle.kts, build.gradle.kts, gradle/libs.versions.toml, gradlew
app/build.gradle.kts
app/src/main/AndroidManifest.xml
app/src/main/java/dev/plainly/launcher/
  MainActivity.kt
  apps/AppEntry.kt        apps/AppIndex.kt      apps/AppRepository.kt
  layout/HomeLayout.kt    layout/LayoutStore.kt
  gesture/SwipeRules.kt
  ui/Theme.kt  ui/HomeScreen.kt  ui/DrawerScreen.kt  ui/SettingsScreen.kt  ui/WelcomeScreen.kt
app/src/test/java/dev/plainly/launcher/   (one test file per logic file)
```

---

### Task 1: Project that builds an installable home app

**Files:** Create the Gradle files, manifest and `MainActivity.kt`.

**Interfaces:** Produces `class MainActivity : ComponentActivity`; commands `./gradlew testDebugUnitTest` and `./gradlew assembleDebug`.

- [ ] **Step 1: Install the Android SDK** into `$HOME/android-sdk` from dl.google.com: `platforms;android-37.0` and the matching build tools. Verify: `sdkmanager --list_installed` shows both.
- [ ] **Step 2: Create the project.** `MainActivity` has two intent filters (`MAIN`+`LAUNCHER`, and `MAIN`+`HOME`+`DEFAULT`), `launchMode="singleTask"`, and shows an empty themed screen.
- [ ] **Step 3: Build.** Run `./gradlew assembleDebug`. Expected: `BUILD SUCCESSFUL` and `app/build/outputs/apk/debug/app-debug.apk`. If the pinned versions are incompatible, use the nearest compatible stable set and record it in `libs.versions.toml`.
- [ ] **Step 4: Check permissions.** Run `aapt2 dump permissions` on the APK. Expected: no `INTERNET`, no `QUERY_ALL_PACKAGES`.
- [ ] **Step 5: Commit** `chore: project skeleton with home intent`

### Task 2: App list, sections and search

**Files:** Create `apps/AppEntry.kt`, `apps/AppIndex.kt`, `apps/AppRepository.kt`; test `apps/AppIndexTest.kt`.

**Interfaces:** Produces
- `data class AppEntry(val packageName: String, val activityName: String, val label: String) { val key: String }` where `key = "$packageName/$activityName"`
- `fun sortApps(apps: List<AppEntry>): List<AppEntry>`
- `fun sectionLetter(label: String): Char`
- `fun searchApps(apps: List<AppEntry>, query: String): List<AppEntry>`
- `class AppRepository(context: Context) { val apps: StateFlow<List<AppEntry>>; fun start(); fun stop(); fun launch(app: AppEntry) }`

- [ ] **Step 1: Write the failing tests**

```kotlin
private fun app(label: String, activity: String = label) = AppEntry("p", activity, label)

@Test fun sortsIgnoringCase() =
    assertEquals(listOf("Calendar", "camera", "Clock"),
        sortApps(listOf(app("Clock"), app("camera"), app("Calendar"))).map { it.label })

@Test fun nonLettersGoUnderHash() {
    listOf("1Password", "@home", "नोट्स", "", "  ").forEach { assertEquals('#', sectionLetter(it)) }
    assertEquals('E', sectionLetter("Éditeur"))
}

@Test fun searchPutsPrefixMatchesFirst() =
    assertEquals(listOf("Calculator", "Camera", "Local"),
        searchApps(listOf(app("Local"), app("Camera"), app("Calculator")), " ca ").map { it.label })

@Test fun twoEntriesInOnePackageStayDistinct() =
    assertNotEquals(app("Phone", "A").key, app("Phone", "B").key)
```

- [ ] **Step 2: Run** `./gradlew testDebugUnitTest`. Expected: FAIL, unresolved references.
- [ ] **Step 3: Implement.** Accents are removed with `Normalizer.Form.NFD`. A blank query returns all apps. `AppRepository` registers `LauncherApps.Callback` in `start()` and unregisters in `stop()`.
- [ ] **Step 4: Run tests.** Expected: PASS.
- [ ] **Step 5: Commit** `feat: app list and search`

### Task 3: Home layout and saving it

**Files:** Create `layout/HomeLayout.kt`, `layout/LayoutStore.kt`; test `layout/HomeLayoutTest.kt`, `layout/LayoutStoreTest.kt`.

**Interfaces:** Consumes `AppEntry.key`. Produces
- `@Serializable data class HomeLayout(val version: Int = 1, val pages: List<List<String>> = listOf(emptyList()), val dock: List<String> = emptyList())`
- `fun HomeLayout.add(key: String, perPage: Int = 24): HomeLayout`
- `fun HomeLayout.remove(key: String): HomeLayout`
- `fun HomeLayout.move(key: String, page: Int, index: Int): HomeLayout`
- `fun HomeLayout.moveToDock(key: String, index: Int): HomeLayout` (dock holds 4)
- `fun HomeLayout.prune(installed: Set<String>): HomeLayout`
- `class LayoutStore(file: File) { fun load(): HomeLayout; fun save(layout: HomeLayout) }`

- [ ] **Step 1: Write the failing tests**

```kotlin
@Test fun addingTwiceKeepsOne() =
    assertEquals(listOf(listOf("a")), HomeLayout().add("a").add("a").pages)

@Test fun fullPageOverflowsToNewPage() =
    assertEquals(listOf(listOf("a"), listOf("b")),
        HomeLayout().add("a", perPage = 1).add("b", perPage = 1).pages)

@Test fun dockRefusesFifth() {
    val full = listOf("a", "b", "c", "d").foldIndexed(HomeLayout()) { i, l, k -> l.moveToDock(k, i) }
    assertEquals(full, full.moveToDock("e", 0))
}

@Test fun pruneRemovesMissingAppsAndEmptyPages() {
    val l = HomeLayout(pages = listOf(listOf("a"), listOf("gone")), dock = listOf("gone2", "a2"))
    assertEquals(HomeLayout(pages = listOf(listOf("a")), dock = listOf("a2")), l.prune(setOf("a", "a2")))
}

@Test fun corruptFileGivesDefaultAndIsKept() {
    val f = tmp.newFile("layout.json").apply { writeText("{\"pages\":[[") }
    assertEquals(HomeLayout(), LayoutStore(f).load())
    assertTrue(File(f.parentFile, "layout.json.bad").exists())
}

@Test fun newerVersionIsNotOverwritten() {
    val f = tmp.newFile("layout.json").apply { writeText("{\"version\":99}") }
    assertEquals(HomeLayout(), LayoutStore(f).load())
    assertTrue(File(f.parentFile, "layout.json.bad").exists())
}

@Test fun savedLayoutLoadsBack() {
    val store = LayoutStore(File(tmp.root, "layout.json"))
    store.save(HomeLayout().add("a"))
    assertEquals(HomeLayout().add("a"), store.load())
}
```

- [ ] **Step 2: Run tests.** Expected: FAIL.
- [ ] **Step 3: Implement.** `save` writes a temporary file then renames it. At least one page always exists. `prune` runs only after the app list has loaded, so an empty first emission never wipes the layout.
- [ ] **Step 4: Run tests.** Expected: PASS.
- [ ] **Step 5: Commit** `feat: home layout model and storage`

### Task 4: Home screen

**Files:** Create `ui/Theme.kt`, `ui/HomeScreen.kt`; modify `MainActivity.kt`.

**Interfaces:** Consumes Tasks 2 and 3. Produces
- `@Composable fun PlainlyTheme(mode: ThemeMode, content: @Composable () -> Unit)`, `enum class ThemeMode { SYSTEM, LIGHT, DARK }`
- `@Composable fun HomeScreen(layout: HomeLayout, apps: Map<String, AppEntry>, onLaunch: (AppEntry) -> Unit, onLayout: (HomeLayout) -> Unit, onOpenSettings: () -> Unit)`

- [ ] **Step 1: Build the screen** to match the "Home" and "Hold an app" designs: date, clock, 4-column pages, swipe-up handle, 4-slot dock.
- [ ] **Step 2: Clock** updates from an `ACTION_TIME_TICK` receiver registered in `onStart` and removed in `onStop`.
- [ ] **Step 3: Long press** shows Move, Remove from home, App info, Uninstall (`ACTION_DELETE`). Move is drag and drop between cells, pages and dock. Long press on empty space opens settings.
- [ ] **Step 4: Icons** are loaded once off the main thread, cached by `AppEntry.key`, and clipped to a rounded square. A package change clears its entry.
- [ ] **Step 5: Verify** `./gradlew testDebugUnitTest assembleDebug lintDebug`. Expected: `BUILD SUCCESSFUL`.
- [ ] **Step 6: Commit** `feat: home screen`

### Task 5: Drawer, search and swipes

**Files:** Create `gesture/SwipeRules.kt`, `ui/DrawerScreen.kt`; test `gesture/SwipeRulesTest.kt`; modify `ui/HomeScreen.kt`.

**Interfaces:** Consumes `sortApps`, `sectionLetter`, `searchApps`. Produces
- `enum class Swipe { UP, DOWN, LEFT, RIGHT }`
- `fun classifySwipe(startX: Float, startY: Float, dx: Float, dy: Float, width: Float, height: Float, edge: Float, bottomInset: Float, minDistance: Float): Swipe?`
- `@Composable fun DrawerScreen(apps: List<AppEntry>, focusSearch: Boolean, onLaunch: (AppEntry) -> Unit, onAddToHome: (AppEntry) -> Unit)`

- [ ] **Step 1: Write the failing tests** (width 1000, height 2000, edge 60, bottomInset 100, minDistance 120)

```kotlin
private fun swipe(x: Float, y: Float, dx: Float, dy: Float) =
    classifySwipe(x, y, dx, dy, 1000f, 2000f, 60f, 100f, 120f)

@Test fun upAndDown() {
    assertEquals(Swipe.UP, swipe(500f, 1500f, 0f, -300f))
    assertEquals(Swipe.DOWN, swipe(500f, 500f, 10f, 300f))
}
@Test fun sideEdgesBelongToAndroid() {
    assertNull(swipe(20f, 900f, 400f, 0f))
    assertNull(swipe(980f, 900f, -400f, 0f))
}
@Test fun bottomInsetBelongsToAndroid() = assertNull(swipe(500f, 1950f, 0f, -600f))
@Test fun shortMoveIsNotASwipe() = assertNull(swipe(500f, 900f, 0f, -80f))
```

- [ ] **Step 2: Run tests.** Expected: FAIL. **Step 3: Implement**; the larger axis wins. **Step 4: Run tests.** Expected: PASS.
- [ ] **Step 5: Build the drawer** to match the design: search field, letter column, A to Z index on the right. Tap or drag on a letter scrolls to the first app at or after it. Use `LazyColumn` with `key = app.key`.
- [ ] **Step 6: Wire** swipe up to the drawer and swipe down to the drawer with search focused. Back and Home close the drawer.
- [ ] **Step 7: Verify** `./gradlew testDebugUnitTest assembleDebug`. Expected: `BUILD SUCCESSFUL`.
- [ ] **Step 8: Commit** `feat: app drawer and search`

### Task 6: Settings and first open

**Files:** Create `ui/SettingsScreen.kt`, `ui/WelcomeScreen.kt`; modify `MainActivity.kt`.

**Interfaces:** Consumes `ThemeMode`. Produces `@Composable fun SettingsScreen(theme: ThemeMode, onTheme: (ThemeMode) -> Unit, onSetDefault: () -> Unit)`; theme and "welcome seen" are kept in `SharedPreferences`.

- [ ] **Step 1: Settings:** Theme (follow system, light, dark) and Set as default home app (`RoleManager.ROLE_HOME`). Rows for later plans are not shown yet.
- [ ] **Step 2: Welcome** matches the design; shown once.
- [ ] **Step 3: Verify** `./gradlew testDebugUnitTest assembleDebug lintDebug`. Expected: `BUILD SUCCESSFUL`.
- [ ] **Step 4: Commit** `feat: settings and first open`

### Task 7: APK and on-phone check

- [ ] **Step 1: Build** the APK and send it to the user.
- [ ] **Step 2: The user checks on their phone:** set as home; open apps; install and uninstall one; rotate; switch dark mode; Back and Home gestures; restart the phone and confirm the layout is kept.
- [ ] **Step 3: Battery:** after a day of normal use, the user reads Android's battery page for the launcher.
- [ ] **Step 4: Fix** what they report, each with a test where the logic allows one.
