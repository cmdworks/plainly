# Everything Plainly can have, within the rules

Rules every feature follows:
- Only public Android features. No root, no ADB tricks, no hidden settings, no copied brands.
- No internet permission. Nothing runs in the background except what the user starts or sets.
- Each built-in app is off until switched on, and asks for access only when it needs it.

**Access** says what the phone asks the user. **Play** says how hard Google Play is likely to be:
*fine* (nothing special), *form* (we explain the use and Google decides), *risk* (may be refused).

## 1. Clock (built in 0.12)
| Feature | Access | Play |
|---|---|---|
| Alarms: repeat days, label, own sound, gentle volume rise, snooze, skip next | Exact alarms, notifications | form |
| Alarm screen over the lock screen | Full-screen notice; if refused, a normal ringing notice | form |
| Still rings after a restart | Start after boot, only to set alarms again | fine |
| Several timers, with names and saved lengths | Same as alarms | form |
| World clock: cities, time difference, "what time is it there at 6 PM?" | None; the phone has the time zones | fine |
| Stopwatch: laps (done), share laps, fastest and slowest | None | fine |
| Bedtime: a reminder, and a dark home at that hour | Notifications | fine |
| Bedtime turns on Do Not Disturb | Do Not Disturb access, given by the user in Android Settings | fine |
| Night clock: dim, large, while charging | Android's own screen saver feature | fine |
| Next alarm on home (done), clock and world clock widgets | None | fine |

## 2. Home and app list
| Feature | Access | Play |
|---|---|---|
| Line icons for every app that has a themed icon, in Plainly's colours | None | fine |
| Icon packs the user installed | None | fine |
| Folders in the app list, sorting by newest | None | fine |
| "Most used" row | Usage access; or count only launches made from Plainly, with no access | fine with our own count |
| Rename apps, choose another icon | None | fine |
| Work profile and Private Space apps | None for work; default home app for Private Space | fine |
| Dots on icons for new notifications | Notification access: Android lets it read every notification | form or risk; off by default |
| Large and small layouts, landscape, foldables, tablets | None | fine |
| Locked layout, so icons can't be moved by accident | None | fine |

## 3. Search
| Feature | Access | Play |
|---|---|---|
| Apps, app shortcuts, sums, settings pages (mostly done) | None | fine |
| Units and time zones: "5 km in miles", "3 PM Tokyo" | None | fine |
| Your notes, never the locked ones | None | fine |
| Contacts: call or message | Contacts. Since 2026 Play wants the contact picker unless full access is core | risk; use pinned people chosen with the picker |
| Files and photos by name | What Files and Gallery already have | as those apps |
| Web search: opens your browser | None | fine |

## 4. Widgets
Clock, battery (done), calendar's next event, notes checklist, world clock, countdown to a date, timer,
one photo, storage. All drawn by Plainly, updated only while home is visible. Access: only calendar and photo need any.

## 5. Notes
Drawing by finger, tables, tags, links between notes, templates, reminders (exact alarms), scan a page to PDF (camera),
voice note inside a note (microphone), share into Notes, save as text or PDF, backup to a file you choose. Play: fine.

## 6. Gallery
Move and hide in albums, favourites (done), trash (done), slideshow, "on this day", search by date, trim video, draw on
photo, remove location before sharing, find duplicates and large files. Access: photos. Play: **form and risk**, because
gallery must be the app's core purpose.

## 7. Files
Zip, storage, search (done). Then: unzip preview, PDF and text viewer, recent files, clean-up of old downloads, USB and
SD, Android's own bin. Access: all files. Play: **form and risk**, for the same reason.

## 8. Calculator
Done: live result, history, scientific, conversions, tip, loan, dates. Then: graph, fractions, constants, number bases,
own saved formulas, percentage-change tool. Currency: only with a rate the user types, as there is no internet. Play: fine.

## 9. Recorder and Scanner
Recorder: trim, marks while recording, folders, skip silence, record with the screen off (a notice stays visible).
Scanner: make QR codes, history (off by default), scan from a picture, add a contact or event, page to PDF. Play: fine.

## 10. New small apps
| App | What | Access | Play |
|---|---|---|---|
| Calendar | Month and day list of the phone's calendars, add event | Calendar | fine to form |
| Reminders | Lists, dates, repeat | Notifications, exact alarms | form |
| Compass and level | Direction and tilt | None | fine |
| Ruler, magnifier, torch | Simple tools | Camera for the magnifier | fine |
| Habits | A dot per day | None | fine |
| Music | Plays audio on the phone | Audio files | fine |
| Reader | PDF and plain text | A file you pick | fine |
| Passwords | Not recommended: a mistake would cost the user too much | - | - |
| Phone, Messages | Only if Plainly becomes the default phone or SMS app. A large job; not recommended | Calls, SMS | risk |

Weather needs the internet, so it stays out. Your weather app's own widget works on home.

## 11. For everyone
More languages, right-to-left, full screen-reader check, bigger touch mode, high contrast, automatic local backup to a
folder you choose, app lock for chosen Plainly apps with fingerprint.

## What Android or Play does not allow
- Replacing the lock screen, the notification shade, quick settings, status bar or recents.
- Changing the system's back and home gestures, or gestures inside other apps.
- Switching Wi-Fi or Bluetooth directly; we open Android's own panel instead.
- Locking other apps reliably, freezing or closing them, clearing their data.
- Double tap to lock needs the accessibility service. Play counts launchers as *not* accessibility tools, so it needs a
  clear notice, consent and a form. It stays optional and may be refused.
- Reading calls or SMS without being the default phone or SMS app.
- Installing or updating apps quietly.

## The main Play risk today
Play judges the whole app by its core purpose, and Plainly is a launcher. These permissions, already in the app, are
meant for other kinds of apps:

| Permission | Used by | Safe replacement |
|---|---|---|
| `USE_EXACT_ALARM` | Timer | `SCHEDULE_EXACT_ALARM`, which the user switches on once |
| `MANAGE_EXTERNAL_STORAGE` | Files | A folder the user picks. Kept since 28 December 2026 by choice; needs Play's form and may be refused |
| `READ_MEDIA_IMAGES`, `READ_MEDIA_VIDEO` | Gallery | Android's photo picker. Kept since 28 December 2026 by choice; needs Play's form and may be refused |
| Accessibility service | Double tap to lock | Leave out |

**Built in 0.12.1:** two builds of the same code. The **Play build** uses the safe replacements,
except where the table says otherwise. The **full build**, from
GitHub, has everything. Android and Play Protect may show extra warnings for apps installed outside Play.

## Order
1. **Clock**, with user-switched exact alarms from the start (this also fixes Timer for Play).
2. **Play build**, so a release is possible.
3. Line icons for all apps, rename, better search.
4. Calendar, reminders and their widgets.
5. Notes, Scanner and Recorder additions.
6. Gallery and Files additions, in the full build.
7. Compass, level, habits and languages.

## How sure the rules are
Checked on 27 December 2026 from search summaries of Google's pages; the pages themselves could not be opened from the
build machine. Read them again before filling in any form:
[sensitive permissions](https://support.google.com/googleplay/android-developer/answer/16558241),
[all files](https://support.google.com/googleplay/android-developer/answer/10467955),
[photos and videos](https://support.google.com/googleplay/android-developer/answer/14115180),
[accessibility](https://support.google.com/googleplay/android-developer/answer/10964491),
[full-screen notices](https://support.google.com/googleplay/android-developer/answer/13392821),
[SMS and calls](https://support.google.com/googleplay/android-developer/answer/10208820),
[exact alarms](https://developer.android.com/about/versions/14/changes/schedule-exact-alarms).
The rules for notification access, Do Not Disturb, calendar and usage access were not found, so their marks are judgement.
