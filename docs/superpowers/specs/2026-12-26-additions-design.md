# Plainly additions

Status: approved 2026-12-26; built stage by stage.

Kept from the launcher design: no internet permission, nothing running in the background, built-in
apps off until switched on.

## Stage 1: Backup and restore
- Settings: "Back up to a file" and "Restore from a file", using Android's file picker (no permission).
- One JSON file with a version number: home layout, dock, gestures, settings, hidden apps, folders.
- Restore asks first, skips apps that are not installed, and rejects files it cannot read.
- With it: a private release key, so later versions always install over each other.

## Stage 2: Folders and hidden apps
- Drag one icon onto another to make a folder; tap to open; name it; hold an app inside to take it out.
- A folder with one app left becomes that app again. Folders may sit in the dock.
- Settings > Hidden apps: hidden apps leave the drawer and search. This tidies, it is not a lock.

## Stage 3: App shortcuts and smarter search
- Hold an icon: the app's own shortcuts above the usual menu (Android offers them only to the home app).
- Search box: show the answer to a sum (calculator engine), "Call 98…" for a number (opens the dialer),
  and "Search the web" (opens the browser).

## Stage 4: Notes
- Built-in app: list, editor that saves as you type, search, delete with confirmation.
- Kept on the phone, included in the backup file. No formatting, no sync.

## Stage 5: Widgets
- Own widgets: clock, battery, photo. Other apps' widgets, with Android's permission dialog.
- Widgets take 2×2 or 4×2 places and icons flow around them, keeping the no-gaps home.
  Alternative not chosen: place anything in any cell (more freedom, much more work).
- Updates stop when home is not on screen. Another app's widget can still use battery on its own.
