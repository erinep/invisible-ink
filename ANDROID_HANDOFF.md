# Invisible Ink Android prototype

The installable app is in **release → InvisibleInk-Android-v0.2.0 → InvisibleInk.apk**.
The Windows app remains separate. Source and local commits are on the `android` branch.

## Install on your Tab S7+

1. Copy `InvisibleInk.apk` to the tablet, for example using a USB cable.
2. Open the file in Samsung My Files and follow Android's installation prompts.
3. Open Invisible Ink, select a book and write with the Staedtler pen.
4. Open Settings and download the English handwriting model while online. Once
   installed, recognition works offline. Pending handwriting is retained without it.

Write is the full writing surface. Mix puts editable text over the handwriting area.
Read displays editable text. Settings contains idle delay, fade duration and Manual
mode. Save ink recognizes pending handwriting; Paragraph inserts a deliberate break.

## New in version 0.2

- Dark mode in the library and Settings, remembered on this tablet.
- A Write-mode excerpt showing nearby text, your insertion point and paragraph breaks.
- Rename section and Reorder sections controls; use the manager's up/down arrows.
- A **+ Paragraph** button at the bottom right, with a paragraph-number confirmation
  and tactile feedback. Earlier unfinished handwriting stays before the new break;
  the next handwriting goes after it. Preview ¶ marks are not part of the saved text.

Install this APK over the first draft to keep your books. The app identity and signing
key are unchanged, and existing libraries require no format migration.

## Save and transfer writing

The status line shows saving, saved, or any save failure. Completed pen strokes are
saved in the background and automatic fades wait for the save to succeed. A normal
app pause or rotation preserves the points already received in an unfinished stroke.
An abrupt process loss during a live stroke can lose samples not yet saved.

Use **Backup and import** in the library or book menu to save a full library backup.
It includes pending handwriting, text, dates, settings and trash. Importing it adds
copies as new books, preserving existing writing. You can also import a Windows
section's UTF-8 `writing.txt` file as a new book. That brings the text and paragraph
breaks; Windows date metadata and unfinished Windows ink are not migrated.

## What was checked

The APK builds successfully. All 33 unit/simulation checks pass, Android lint has no
errors, and six tests pass on a real Android API 33 emulator. Those cover native
recognition, model download, saving and reload, Activity recreation, partial stroke
recovery, backup/import and invalid-file rejection, and keyboard layouts in both
orientations. Recognition also passed with no active emulator network after model
download. Tablet screenshots were inspected.
The version 0.2 checks also cover dark appearance and recreation, the Write excerpt,
paragraph placement with pending/in-flight ink, rename/reorder persistence and
preservation of unfinished strokes.

## What still needs your tablet

Write a few natural phrases with your palm resting on the screen. Check pressure,
latency, recognition accuracy, zero-delay fading and your pen's eraser if present.
Emulator testing cannot establish these physical qualities.

This is a working prototype, not full Windows feature parity. Undo ink removes the
last unrecognized stroke; shared text/ink undo-redo, margin date
annotations and more paper/font options remain follow-up work. An eraser tap uses
the same last-stroke removal, rather than spatial erasing. This is a locally signed
debug build, with no GitHub publishing or Play Store release.
