# Better built-in apps

Status: approved 2026-12-27; built stage by stage.

Rules kept: no internet permission; nothing runs in the background except a timer you start; each app
is off until switched on; each asks for a permission only when it is opened and needs it.
The aim is the simplicity of Apple's apps, with our own look, icons and names.

## 1. Notes
- Titles, headings, bold, bullet lists and checklists you can tick.
- Pin, folders, and "Recently deleted" for 30 days (today a delete is final).
- Photos below a note's text, undo and redo, share as text.
- Lock a note with fingerprint or screen lock. This hides it in the app; locked notes are left out of
  the backup file unless the person chooses to include them, because that file is not encrypted.
- Backup becomes one zip file, so note photos are included. Old backup files must still restore.
- Existing notes carry over unchanged.

## 2. Gallery
- Select many: share, delete, add to favourites.
- Favourites, and "Recently deleted" using Android's own trash.
- Crop, rotate and simple light adjustments, saved as a copy so the original stays.
- Play videos inside the app. Photo details: date, size, place on disk.

## 3. Calculator
- Unit converter: length, weight, temperature, area, volume, speed, data.
- Everyday sums: percentage off, tip and split, loan payment, days between dates.
- Currency only with a rate typed by hand: live rates need internet.

## 4. Quick tools
- Timer and stopwatch. A running timer shows a notification.
- QR and barcode scanner (camera). Shows the content first; never opens a link by itself.
- Voice recorder.

## 5. Files
- Browse, search, sort; copy, move, rename, delete; zip and unzip; what is using storage.
- Decision needed before building, because Android offers two ways:
  - Chosen folders only: no special permission, but Android does not let an app be given the whole
    storage or the main Downloads folder.
  - All files access: a real file manager. Google Play reviews it and may refuse it in a launcher.
- Decided: full access in the version installed from GitHub, and no Files app in the Play version.

## Left out
Alarms (a missed alarm is serious; the phone's clock is safer), live currency, cloud sync, music player.
