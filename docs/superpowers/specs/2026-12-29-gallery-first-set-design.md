# Gallery, first set

**Why:** see many pictures at the size you want, and handle many at once.
Rules stay as before: no internet, nothing in the background, Plainly's own look.

## 1. Pinch the photo grid
- Four sizes. On a normal phone: 2, 3 (as now), 5 and 9 pictures in a row. Wider screens get more in each.
- Pinch out for larger, pinch in for smaller, one step at a time. A long pinch can go several steps.
- The picture under your fingers stays in place. Pictures slide to their new spots.
- The smallest size is grouped by month, the others by day. The large opening picture stays only at the normal size.
- Gallery remembers the size.
- Screen readers get "Larger pictures" and "Smaller pictures" actions, as they can't pinch.
- Albums and the opened photo don't change.

## 2. Select many
- Hold a picture, then slide: everything between the first and the finger is selected. Sliding back unselects.
- Near the top or bottom edge the grid scrolls by itself.
- While selecting, each day heading has "Select all" for that day.

## 3. Do more with the selection
- The title shows the count and the size, such as "24 selected · 86 MB".
- "More" holds **Move to album** and **Copy to album**, with existing albums and "New album".
- Android asks before anything is moved. A new album is made in Pictures.
- Copy never overwrites. If one item fails, the others still go and a message says how many failed.
- Limit: Android only lets photos live in DCIM or Pictures, so other folders aren't offered.

## Approaches for the pinch
1. **Steps, with pictures sliding into place (chosen).** Uses the grid we have. Small, calm, light on battery.
2. Free, continuous zoom. Feels more fluid, but needs much more code and memory.
3. Plus and minus buttons. Simplest, but not a pinch.

## Not in this set
Finding copies and big videos, removing location, comparing photos, slideshow, "On this day".

## Checks
- Tests first: size steps, month grouping, range selection, size total, target folders, the screen itself.
- On the phone, with test pictures I make and remove: pinch, sliding select, copy, move.
- Robolectric can't fake a real pinch well or decode pictures, so those are checked on the phone.
