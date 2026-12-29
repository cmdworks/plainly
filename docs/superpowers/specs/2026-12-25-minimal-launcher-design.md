# Minimal launcher for Android: design

Status: draft, waiting for your approval. Lines marked **(my call)** are choices you have not confirmed.

## What and why

A clean, iOS-inspired home screen for Android, with simple apps in the same style that you turn on from its settings. It should use close to no battery. It is its own design, not a copy of iOS: no Apple icons, fonts, wallpapers or names.

## Goals

- A calm home screen: lots of space, rounded icons, a dock, light and dark themes.
- Calculator and gallery built in, each with an on/off switch.
- No background work at all.

## Not in the first version

Control centre, notification shade changes, notification badges, icon packs, work profile apps, cloud sync, photo editing, calculator history. **(my call)**

It fails if it feels heavy or cluttered, asks for permissions before they are needed, or shows up in battery use while you are not using it.

## Approaches

1. **One app with the extra apps built in (chosen).** One install, shared style, real on/off switches. Everything updates together.
2. **Separate plugin apps.** Smaller launcher and separate permissions, but each needs its own download and install, and more upkeep.
3. **Google Play on-demand modules.** Small first download, but it only works through Google Play.

## Screens

**Home**
- Time and date at the top, updated only while the screen is visible.
- Only the apps you choose, four across, on one or more swipeable pages. A small handle shows that you can swipe up.
- A dock of four apps with a translucent fill. No live blur, to save power. **(my call)**
- Long-press an icon to move it, move it to the dock, remove it from home, see app info or uninstall.
- Swipe down to search apps by name.
- New apps appear in the drawer only. Uninstalled apps disappear from both.

**App drawer**
- Swipe up from home: every installed app in an A to Z list, search at the top, no categories.
- Long-press an app to add it to home, see app info or uninstall.

**More features**
- A to Z letters down the right side of the drawer; tap or drag to jump.
- Folders: drag one app onto another, then name it.
- Holding an app also shows that app's own shortcuts, when it has them.
- Hidden apps leave the drawer and search but stay installed. This is tidying, not security.
- Backup saves layout and settings to a file you choose; restore reads it back.

**Widgets**
- Hold empty space on home, then Add a widget.
- Widgets from other apps work: add, move, resize, remove. Android asks once for permission.
- Built in: clock and date, battery, one chosen photo. These are drawn by the launcher itself and do not work in other launchers. **(my call)**
- The launcher listens for widget updates only while home is visible. Another app's widget can still wake that app on its own schedule, which the launcher cannot control.
- Backup remembers where widgets were; other apps' widgets must be allowed again after a restore.

**Gestures**
| Gesture on home | Starts as |
|---|---|
| Swipe up | App drawer (fixed) |
| Swipe down | Search |
| Swipe right / left | An app you choose; with several home pages, only past the first or last page |
| Double tap on empty space | Lock screen, off until you allow it |

- Each except swipe up can be: open an app, search, app drawer, notifications, flashlight, lock screen or nothing.
- Android's system gestures are never blocked or replaced. Swipes that start at a screen edge stay with Android.
- Lock screen and notifications need an Accessibility service, asked for only if you choose one of them. It listens to no events and reads no screen content.

**Launcher settings** (its own icon, also reachable by long-pressing empty space)
- Apps: Calculator and Gallery switches, both off at first.
- Gestures, hidden apps, back up and restore.
- Icons and grid: 4 or 5 in a row, icon size, icon shape, show or hide app names.
- Theme: follow system, light, dark (true black).
- Set as default home app.

**Calculator**
- Add, subtract, multiply, divide, percent, sign, decimals, delete and clear.
- Exact decimal arithmetic, so 0.1 + 0.2 shows 0.3. Dividing by zero shows a message.

**Gallery**
- Photos and videos on the phone: a date-ordered grid, albums, full-screen view with zoom, share, delete with Android's confirmation.
- Videos open in the phone's video player. **(my call)**
- Asks for photo access when first opened. If access is refused or partial, it says so and offers to change it.

## How it is built

- Kotlin and Jetpack Compose, Android 11 and later. **(my call)**
- One app. Calculator and gallery are separate modules. A switch enables or disables that app's home screen entry, so a disabled app has no icon and cannot run.
- The launcher reads installed apps through Android's launcher interface and listens for installs and removals only while it is alive.
- Layout and settings are saved on the phone. No internet permission.

## Battery rules

- No services (except the optional Accessibility service above, which stays idle), scheduled jobs, alarms, wake locks or polling.
- Nothing redraws while the home screen is hidden.
- Animations only in response to touch.
- Icons are loaded once and cached.

## Order of work

1. Launcher: home, dock, drawer, search, settings
2. Gestures, folders, hidden apps, icons and grid, backup
3. Widgets
4. Calculator
5. Gallery

Each step ends with an installable APK.

## How we check it

- Automated tests for calculator arithmetic, icon layout and the switches.
- On your phone: set it as home, try each screen, then check Android's battery page after a day.
- The build machine has no phone or emulator hardware support, so look and feel has to be checked on your phone.

## Limits and open points

- Installed directly as an APK. **(my call)** Publishing on Google Play later needs a check of its photo permission rules.
- The APK build downloads tools from dl.google.com, now allowed in this environment.
- The app is called Plainly.

## Left to the builder

Exact spacing, colours, icon shape, animation timing and code structure inside each module.
