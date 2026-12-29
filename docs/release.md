# Releasing on Google Play

## Build
1. The release key is `keys/plainly-release.jks` (never committed). To make a different one:
   `keytool -genkeypair -v -keystore upload.jks -alias upload -keyalg RSA -keysize 2048 -validity 10000`
2. Create `keystore.properties` with `storeFile`, `storePassword`, `keyAlias`, `keyPassword`.
3. Raise `versionCode`, then run `./gradlew bundlePlayRelease`.
   Upload `app/build/outputs/bundle/playRelease/app-play-release.aab`.

There are two builds of the same app, with the same name and key:
- **play**: for Google Play. No accessibility service. Gallery can see all photos and Files all files, once allowed.
- **full**: for installing by hand (`./gradlew assembleFullRelease`). It also locks the screen or
  opens notifications by gesture.

What differs is in `app/src/play` and `app/src/full`; the rest is shared.

## Play Console
- Developer account (one-time fee).
- Personal accounts created after 13 November 2023: a closed test with 12 testers for 14 days first.
- Privacy policy at a public web address (`privacy.md`, with a contact added).
- Data safety form: no data collected or shared.
- Store listing: icon, feature graphic, screenshots, descriptions.

## Declarations Play asks for
- All photos and videos: `READ_MEDIA_IMAGES` and `READ_MEDIA_VIDEO`. **Play may refuse this.** It is meant for apps whose
  core purpose is managing photos, and Plainly is a launcher. Say in the form why Android's picker is not enough: Gallery
  shows every photo by day and album. If refused, go back to the picker, which was in b4844c0
  ([the rule](https://support.google.com/googleplay/android-developer/answer/14115180)).
- All files: `MANAGE_EXTERNAL_STORAGE`. **Play may refuse this too**, and is stricter here: it is for file managers and a
  few other kinds of apps, as their core purpose, promoted in the store description. The form must say why Android's
  folder picker is not enough. An app that breaks the rule can be removed. If refused, go back to the folder picker, which
  was in b4844c0 ([the rule](https://support.google.com/googleplay/android-developer/answer/10467955)).
- Exact alarms: `SCHEDULE_EXACT_ALARM`, which people switch on themselves. `USE_EXACT_ALARM` is not used.
- Full-screen notices: an alarm clock.
- Foreground service `systemExempted`: a ringing alarm.
