# Calculator and Gallery Implementation Plan

**Spec:** `../specs/2026-12-25-minimal-launcher-design.md`, "Calculator", "Gallery", "How it is built".

Each is its own activity with its own icon, disabled until switched on in Settings. Built-in apps
offer no Uninstall (that would remove Plainly itself).

1. `calculator/Calculator.kt`: pure state, `press(key)`. BigDecimal, × ÷ first. Unit tests.
2. `BuiltIn.kt` switches, settings rows, menus without Uninstall. App tests.
3. `calculator/CalculatorActivity.kt`. Touch tests.
4. `gallery/Media.kt`: day sections, albums, access state. Unit tests.
5. `gallery/`: MediaStore loading, grid, albums, viewer with zoom, share, delete with Android's
   confirmation, videos in the phone's player. Screen tests with sample items.
