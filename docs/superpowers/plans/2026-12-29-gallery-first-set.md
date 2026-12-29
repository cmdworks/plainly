# Gallery First Set Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Pinch the photo grid through four sizes, select many by sliding, and move or copy them to albums.

**Architecture:** Pure rules (sizes, grouping, ranges, target folders) go in new `gallery/Grid.kt`. Gestures stay in `GalleryScreen.kt`. Android file work goes in new `gallery/Albums.kt`, called from `GalleryActivity`.

**Tech Stack:** Kotlin, Jetpack Compose, MediaStore, Robolectric.

**Spec:** `docs/superpowers/specs/2026-12-29-gallery-first-set-design.md`

## Global Constraints
- minSdk 30. Both builds (play and full) share this code. No new dependency. No internet permission. Nothing in the background.
- Look: existing parts from `ui/` only (`Bar`, `BarButton`, `BarText`, `AppMenu`, `Page`, `LineField`, `MainButton`, `NoticeDialog`).
- Branch `gallery-grid`, from `main` once `ring-screen-back` is merged. Commit only when the user asks.
- `versionCode` 18 (`versionName` 0.15.0); raise it again for every further install.
- Before editing: `tracewise note --why "<why>" --before <files>`.
- Tests: `./gradlew testPlayDebugUnitTest testFullDebugUnitTest lintPlayDebug lintFullDebug`. Known Mac-only failure: `FileWorkTest.renamingNeverReplacesAFileThatDiffersOnlyInCapitals`.
- On the phone, use only test pictures you make, and remove them.

## Review Focus
1. Two folders with the same album name (`DCIM/Camera`, `Pictures/Camera`): move goes to the folder of that album's newest item (Task 4).
2. A file of the same name already in the target: nothing is overwritten; a failed item is counted and reported (Task 4, phone).
3. A new album name that is blank or has `/` or `..`: cannot be saved (Task 4).
4. Gallery recreated while Android asks permission to move: the move still happens (Task 4).
5. A selected picture deleted by another app: it leaves the count and size (Task 3).

---

### Task 1: Pinch the grid

**Files:** Create `app/src/main/java/dev/plainly/launcher/gallery/Grid.kt`; modify `GalleryScreen.kt`, `Media.kt`; test `app/src/test/java/dev/plainly/launcher/gallery/GridTest.kt`, `GalleryScreenTest.kt`.

**Produces:**
- `const val NORMAL_SIZE = 1` (levels `0..3`)
- `fun columns(level: Int, base: Int): Int` — `base` is today's `(maxWidth / 130.dp).toInt().coerceAtLeast(3)`; result `base-1, base, base+2, base+6`
- `fun byMonth(items: List<MediaItem>, zone: ZoneId): List<Pair<LocalDate, List<MediaItem>>>` (date = first of month)
- `fun monthLabel(month: LocalDate, today: LocalDate): String` — "December", or "December 2025" for another year

- [ ] Write failing tests:
```kotlin
@Test fun fourSizes() { assertEquals(listOf(2, 3, 5, 9), (0..3).map { columns(it, 3) }) }
@Test fun months() {
    assertEquals(listOf(LocalDate.of(2026, 12, 1), LocalDate.of(2026, 11, 1)), byMonth(items, ZoneOffset.UTC).map { it.first })
}
// GalleryScreenTest
@Test fun pinchingChangesTheSizeAndItIsRemembered()   // pinch in on the grid: month heading shown, "Today" gone; recompose: still so
@Test fun screenReadersCanChangeTheSize()             // custom actions "Larger pictures" and "Smaller pictures" do the same
```
- [ ] Run them; expect failure (unresolved names, then missing heading).
- [ ] Implement. One step per 1.3× change of finger distance; several steps in one long pinch. Consume only two-finger events, so one finger still scrolls. Keep the item under the pinch centre in place (`grid.scrollToItem`). `Modifier.animateItem()` on tiles. `Opening` only when `level == NORMAL_SIZE`. Month grouping at level 3; `Scrubber` takes whichever list is shown. Store level in `getSharedPreferences("gallery", 0)`, key `size`, clamped to `0..3`.
- [ ] Run all tests; expect pass.

### Task 2: Slide to select, and "Select all"

**Files:** modify `Grid.kt`, `GalleryScreen.kt`; test `GridTest.kt`, `GalleryScreenTest.kt`.

**Produces:** `fun dragged(before: Set<Long>, order: List<Long>, from: Long, to: Long): Set<Long>` — `before` plus everything between `from` and `to`, either direction.

- [ ] Write failing tests:
```kotlin
@Test fun rangeEitherWayAndBack() {
    val order = listOf(1L, 2L, 3L, 4L)
    assertEquals(setOf(2L, 3L, 4L), dragged(emptySet(), order, 2, 4))
    assertEquals(setOf(1L, 2L), dragged(emptySet(), order, 2, 1))
    assertEquals(setOf(4L, 2L), dragged(setOf(4L), order, 2, 2))
}
// GalleryScreenTest
@Test fun holdThenSlideSelectsAllBetween()   // long press first tile, move to third: "3 selected"
@Test fun selectAllOfADay()                  // while selecting, "Select all" by "Today": "2 selected"
```
- [ ] Run; expect failure.
- [ ] Implement with `detectDragGesturesAfterLongPress` on the grid (replaces the tile's `onLongClick`; keep a semantic long-click "Select" on each tile). Find the tile under the finger from `grid.layoutInfo.visibleItemsInfo`, using ids as keys; include the three `Opening` tiles. Within 80.dp of the top or bottom, scroll while the finger stays.
- [ ] Run all tests; `selectingSeveral` must still pass.

### Task 3: Size of the selection

**Files:** modify `Media.kt` (`MediaItem` gets `size: Long = 0, folder: String = ""`), `MediaStoreSource.kt` (`SIZE`, `RELATIVE_PATH`), `GalleryScreen.kt`; test `GalleryScreenTest.kt`.

- [ ] Write failing test: two items of 40_000_000 and 46_000_000 bytes selected shows `"2 selected · 86 MB"`; then drop one from the list: `"1 selected · 40 MB"`.
- [ ] Run; expect failure. Implement with `sizeLabel(chosen.sumOf { it.size })`; with size 0 show no size. Run all tests.

### Task 4: Move to and copy to album

**Files:** create `gallery/Albums.kt`; modify `Grid.kt`, `Media.kt` (`GalleryActions`), `GalleryScreen.kt`, `GalleryActivity.kt`, `app/build.gradle.kts`; test `GridTest.kt`, `GalleryScreenTest.kt`.

**Produces:**
- `data class Target(val name: String, val folder: String)`
- `fun targets(items: List<MediaItem>): List<Target>` — one per album name, folder of its newest item, only folders starting `DCIM/` or `Pictures/`, never trashed
- `fun newTarget(name: String) = Target(name, "Pictures/$name/")`
- `GalleryActions.move: (List<MediaItem>, String) -> Unit`, `.copy: (List<MediaItem>, String) -> Unit`
- `fun moveTo(context: Context, items: List<MediaItem>, folder: String): Int` and `copyTo(...)` in `Albums.kt`, returning how many failed

- [ ] Write failing tests:
```kotlin
@Test fun onlyPhotoFoldersAndTheNewestWins()  // DCIM/Camera (newer) beats Pictures/Camera; Download/ is not offered
@Test fun moveAndCopyFromMore()               // More > "Move to album" > "Screenshots" calls move with "Pictures/Screenshots/"
@Test fun aNewAlbumNeedsAPlainName()          // "Save" disabled for "", "a/b", ".."; "Trip" calls copy with "Pictures/Trip/"
```
- [ ] Run; expect failure.
- [ ] Implement the screen: `BarButton(Glyph.MORE, "More")` in the selection bar; `AppMenu` with "Move to album", "Copy to album"; an album page with "New album", using `validName` from `files`.
- [ ] Implement the files: move = `MediaStore.createWriteRequest` then `update(RELATIVE_PATH)` off the main thread; keep the pending ids and folder in `onSaveInstanceState`. Copy = insert with `IS_PENDING`, same name, type and `DATE_TAKEN`, stream the bytes, delete the new row if it fails (as `saveEdited` does). At most 2,000 per move. If any failed, show a `Notice`: "N items could not be moved." / "copied."
- [ ] Set the version. Run all tests and `./gradlew assemblePlayRelease`; lint 0 errors.
- [ ] On the phone (user unlocks): make test pictures in `Pictures/PlainlyTest`; pinch all sizes, slide-select, copy, move, a same-name move; compare with `adb shell ls`; remove the test pictures; check the crash log.
