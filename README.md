<div align="center">

<h1><picture>
<source media="(prefers-color-scheme: dark)" srcset="docs/logo/horizontal/plainly-horizontal-reversed.svg">
<img src="docs/logo/horizontal/plainly-horizontal-color.svg" width="360" alt="Plainly">
</picture></h1>

**A calm home screen for Android, with the small apps you use every day built in.**<br>
No internet permission. No ads. No accounts.

<a href="https://github.com/cmdworks/plainly/releases/download/v0.17.2-beta.1/Plainly-0.17.2-beta.1.apk"><img src="docs/pictures/download.svg" width="280" height="60" alt="Download the beta for Android"></a>

0.17.2 beta 1 · Android 11 or newer · 5.6 MB · [All releases](https://github.com/cmdworks/plainly/releases)

<img src="docs/pictures/home.png" width="24%" alt="Home screen with a large clock, two widgets and icons"> <img src="docs/pictures/home-dark.png" width="24%" alt="The same home screen in dark colours"> <img src="docs/pictures/notes.png" width="24%" alt="Notes, with a pinned checklist"> <img src="docs/pictures/calendar.png" width="24%" alt="Calendar with a month and the day's events">

</div>

> [!WARNING]
> **This is a beta.** It has been tried on one phone so far, and some new parts, such as scanning paper, not yet.
> Save a backup in Settings now and then, and [tell us what breaks](https://github.com/cmdworks/plainly/issues).

## What it does

**Home:** a large clock, your next event or alarm, widgets, folders and favourite people. Choose the colour, the icon
shape and size, and 4 or 5 icons in a row. Search finds apps, notes, files, events and phone settings, and does sums.

**Built-in apps:** each one is off until you switch it on in Settings.

| App | What you can do |
| --- | --- |
| Calculator | Everyday and scientific sums, units, tips, loans and dates |
| Gallery | Photos and videos by day and album; crop, draw, write, hide parts, cut videos, free up space |
| Notes | Checklists, photos, folders, locked notes, reminders |
| Clock | Alarms, world time, timers, stopwatch, bedtime |
| Scanner | Read and make QR codes, scan paper into a PDF |
| Recorder | Record and play sound |
| Files | Browse, move, zip and find large files |
| Calendar | See the events already on your phone |
| Habits | Tick off each day and see your week |

<div align="center">
<img src="docs/pictures/calculator.png" width="24%" alt="Calculator"> <img src="docs/pictures/habits.png" width="24%" alt="Habits, with a week of ticks"> <img src="docs/pictures/hindi.png" width="24%" alt="Settings in Hindi">
</div>

It speaks English and Hindi, and is made for phones and tablets.

## Your privacy

Plainly has no permission to use the internet, so it cannot send your data anywhere. It asks for a permission only when
a feature needs it. Read the [privacy policy](docs/privacy.md).

## Install

1. Tap **Download the beta** on your Android phone and open the file.
2. Android asks if your browser may install apps. Allow it for this one, and switch it off again afterwards if you like.
3. Open Plainly and choose **Set as home app**. You can go back to your old home screen in Android's settings at any time.

A newer version installs over the old one and keeps your home screen and notes.

## Build it yourself

You need JDK 21 and the Android SDK.

```bash
./gradlew assembleFullDebug testFullDebugUnitTest
```

There are two builds: `full`, the one to download here, and `play`, made for Google Play. `full` can also lock the screen or
open notifications with a gesture, through an accessibility service that you switch on yourself.
[More about releases](docs/release.md).

## Thanks

The calculator engine comes from [ZiraCode](https://github.com/ZiraCode/calculator), under the
[MIT licence](third_party/ziracode-calculator.txt). The other licences are in the app, under Settings.
