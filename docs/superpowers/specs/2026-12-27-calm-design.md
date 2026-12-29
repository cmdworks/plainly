# One line, one dot

Status: proposed, waiting for approval. Picture: `2026-12-27-calm-design.png`.

Aim: calm and premium with a look of our own. We keep the habits that make iOS calm (few things on
screen, large titles, soft movement, the same rules everywhere) and none of its appearance.

## The idea
A thin line is the horizon; one ember dot marks where you are. On home the dot moves along the horizon
through the day. The same two parts make the switch, slider, progress, photo date bar, timer and recorder.
The dot is never decoration on a screen: it shows a position, a finished item or the main action.
- Sky above the line holds the one thing that matters (time, result, timer). Ground below holds the controls.
- Colours, light set (the default): Air #FBFCFB sky, Frost #F0F4F2 ground, white tiles and bar, Ink #1B2A24 text,
  #5A6962 second text, Ember #F26A3D dot. Orange text uses #B8431B, because Ember is too pale to read.
  Night: #101714 sky, #161F1B ground. "Deep green" (Mist #E3E9E6, Pine #17332A) stays as a second set.
- Type: Familjen Grotesk for numbers (regular weight) and titles (medium), Hanken Grotesk for the rest (both open licence, bundled).
- Icons: our own thin lines, each with one dot. Tiles have three round corners and one small one.
  Other apps' icons keep their picture and get the same tile shape.
- Lists are open rows with time or size in a column on the left. No cards, no arrows.
- One white bar at the bottom with a soft shadow, within thumb reach: back on the left, the main action on the right.
- The dot on home is moved with the clock, once a minute while home is visible: no extra battery work.

## What is wrong today (measured in 0.10.0)
- 22 text sizes and 12 corner sizes across the screens.
- Buttons drawn with letters (⋯ ↶ ♡ ◉), so they change shape between phones.
- Going back is "Done", "Close", "Up", "Back" or nothing, depending on the app.
- Almost nothing moves: one animation in the whole app; pages and menus simply appear.
- Android's own switches, sliders and pop-up menus beside our own cards.
- Settings is one long list without icons or explanations.

## Rules kept
No internet permission. Nothing in the background except a timer. Animation only while touching or
opening something, never idle; it follows Android's "remove animations". Text follows the phone's
text size. Every button at least 48dp with a spoken name.

## 1. Shared look (everything else builds on this)
- Text sizes: 120 and 80 numbers, 40 title, 22 app names, 17 row, 15 detail, 14 small, 13 icon label.
- The parts above as one kit: line-and-dot switch, slider and progress, bottom bar, open row, icon set,
  tile shape, and a panel that opens from the held icon or the bottom bar in place of pop-up menus.
- Every screen moved onto the kit, light and dark.

## 2. Movement and touch
Only four movements, used everywhere, so the whole app has one rhythm:

| Movement | Time | Used for |
|---|---|---|
| Open | 380 ms, slows down as it arrives | an app out of its icon, a photo out of the grid, a panel |
| Close | 240 ms, quicker than opening | the same, back to where it came from |
| Slide | 320 ms, slows down as it arrives | the dot on switches, sliders and progress |
| Touch | 160 ms | colour change, a button pressed in to 94% |

- List rows arrive 30 ms after each other, the first six only.
- Every movement can be stopped or turned round halfway by a tap or the back gesture.
- Pages follow the finger on Android's back gesture; panels are dragged down to close.
- Only position, size and transparency move, which the phone draws cheaply. Nothing moves on its own.
- "Remove animations" in Android switches all of it off.
- A short tick from the phone on switches, ticks and picking up an icon.
- Undo in place of "are you sure?" wherever undoing is possible.
- Check on a phone: no dropped frames while opening Notes, the drawer and Gallery with 5,000 photos.

## 3. Home and drawer
- Hold an icon: the rest dims, and the menu sits beside the icon.
- "Edit home" mode with Done, in which icons and widgets are moved and removed.
- Folders open as a panel over a dimmed home.
- One search, pulled down on home: apps, notes, settings and sums (no contacts: that needs another permission).
- Icon style: as made, or one calm tint. Text size and grid 4 or 5 wide.
- Widgets: one set of sizes and corners; new ones for a note, a timer and the month.

## 4. Settings
- Groups with icons: Home screen, Apps, Look, Gestures, Backup, About. Built-in apps each get one line
  on what they do and what they may use.
- Colour sets: Light, Deep green, four more, or taken from the wallpaper. A wallpaper photo can replace sky and ground.

## 5. The apps
- Notes: rows under Today / This week / Earlier; swipe to pin or delete; photos in the text.
- Gallery: tighter grid, pinch to change its size, month scrubber; bars hide on a tap; swipe down to close.
- Calculator: Tools as a list with icons; swipe the display to delete a digit.
- Timer: the dot travels along the line, last used times, several timers.
- Recorder: live wave, skip 15 seconds. Scanner: result on the ground under the camera.
- Files: photo previews, favourites, recent files, "Recently deleted" for 30 days.

## Order
1, then 2, 3, 4, 5. Each is a version to test. Stage 1 changes every screen, so nothing else starts before.

## Left out
Blur behind panels (costs battery; dimming does the job), Apple's icons, font and layouts (not ours to use), a notification badge (needs reading every notification), control centre and lock screen
(Android does not let a launcher replace them).
