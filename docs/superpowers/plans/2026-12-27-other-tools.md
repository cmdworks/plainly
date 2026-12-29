# Gallery, Calculator, Quick Tools and Files Plan

**Spec:** `../specs/2026-12-27-tools-design.md`, stages 2 to 5. One commit per stage, tests first.

- **Gallery:** Android's own trash and favourite requests, so Android asks before anything changes. Edits
  are a small `Edits` value (turns, crop, light) drawn onto a new JPEG in `Pictures/Plainly`.
- **Calculator:** units and sums are plain Kotlin; one Tools page shows them.
- **Timer:** no service. An exact alarm rings it; the notification counts down by itself.
- **Scanner:** CameraX and ZXing, both on the phone. A link is shown in full and opened only by a tap.
- **Recorder:** the screen stays on while recording, and leaving saves the recording, so nothing
  records in the background.
- **Files:** full access, asked for on opening. File work is plain Kotlin on `java.io.File`. A Play build
  must leave out this app and `MANAGE_EXTERNAL_STORAGE`.
