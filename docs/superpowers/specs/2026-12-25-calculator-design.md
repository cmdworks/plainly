# Scientific calculator

Approved by the user 2026-12-25; replaces "no calculator history" in the launcher design.

- Result shows while typing; = keeps it.
- Scientific keys behind a "Sci" button (remembered): ( ) √ xʸ x² sin cos tan ln log π e ! 1/x 2nd, DEG/RAD.
- Last 50 calculations, kept only on the phone (left out of backups). Tap to reuse; clear all.
- Hold the result to copy it.

## Approaches
1. EvalEx library: exact decimals, needs an Android 11 check.
2. Extend our own code: smallest, more to write.
3. **Chosen by the user:** copy an MIT calculator app. ZiraCode/calculator: separate tested engine
   with live preview. Uses doubles shown to 12 digits. Its screens are redrawn in Plainly's style.
