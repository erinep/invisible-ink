# Invisible Ink for Android

Native tablet prototype for Samsung Tab S7+ and a Staedtler digital pen.
The Windows app is separate and unchanged. Work is on the `android` Git branch.

## Build

Java 17, Android SDK platform 35 and Android build tools are required. The Gradle
8.9 wrapper is included and verifies its distribution checksum. Set `JAVA_HOME`
and `ANDROID_HOME`, or use the existing workspace-local `.android-tools` setup.

From the project root in PowerShell:

```powershell
./Build-Android.ps1 -Verify
```

The installable debug APK is `Android/app/build/outputs/apk/debug/app-debug.apk`.
The current verified copy is also in `release/InvisibleInk-Android-v0.2.0/InvisibleInk.apk`.
Copy it to the tablet and open it in My Files to install. Android may ask to allow
installation from that app. Future builds can update this installation when signed
with the same debug key. This is a local test build, not a Play Store release.

## Use

Open a book, then write on the paper with the pen. Fingers do not draw. Completed
strokes are saved in the background; the status line distinguishes saving, saved
and save failures. A live stroke is kept in memory until pen-up or an ordinary
app lifecycle interruption; abrupt process loss during that stroke cannot recover
samples that have not yet been saved.

Settings contains the idle delay, fade duration, Manual mode, and English model
download. Download the English model once while online. Recognition then runs
on the tablet. Writing can continue without the model, with original ink retained
for later recognition. `Save ink` explicitly recognizes pending handwriting.

Automatic recognition waits for at least a 1.5 second pen pause even if the visual
idle delay is zero. This lets letters that disappear between strokes be recognized
as a phrase. Visual fading and recognition are independent.

Write uses the full writing surface. Mix shows editable prose over a writing area.
Read shows editable prose. The bottom-right **+ Paragraph** button inserts a deliberate
line break and confirms the new paragraph with a brief message and tactile feedback.
Handwriting already written stays before the break; subsequent handwriting starts
after it, even if recognition is still running. Keyboard Enter follows the same rule.
Recognition line wrapping is joined with spaces rather than creating extra paragraphs.
Pending ink
keeps its captured insertion destination when you type elsewhere. Date ranges are
retained in metadata; the current reading UI displays a section date summary.

The book menu renames books and sections, moves a section to trash, restores it,
and exports the current section's text using Android's share chooser. `Undo ink`
removes the last unrecognized stroke; a pen eraser tap invokes the same action.

Turn on **Dark mode** in the library or Settings. The preference is remembered on
this device and covers the paper, pen, text and dialogs. Write mode has a short
excerpt above the paper showing the insertion point, current paragraph number and
paragraph breaks (¶); these preview marks do not enter your saved writing.
Use **Rename section** or **Reorder sections** at the top of a book, or the
**Rename / reorder** option inside Sections. The manager's arrows move sections
earlier/later and preserve their text, pending ink, dates and selection. An empty
section name returns to the untitled label.

`Backup and import` is available in the library and book menu. Save a full library
backup using Android's file picker; the JSON includes text, pending handwriting,
pressure, dates, settings and trash. Importing a backup adds independent copies as
new books and keeps your existing library and current selection. Importing the
same backup twice creates two copies. An invalid backup leaves the library intact.
Files are read and written in the background, with progress and errors in the status
line. Use the file picker to choose local tablet storage or another installed provider.

To bring writing over from Windows, copy a section's UTF-8 `writing.txt` file to the
tablet, then choose `Import text file as a new book`. Unicode and deliberate paragraph
breaks are preserved. Plain-text imports receive an import date; Windows metadata
and unfinished Windows ink are not included. Full Android backups preserve the
metadata and pending ink for Android writing. Import files currently have a 32 MB limit.

Current verification: APK build and Android lint passed (0 errors), along with
33 JVM/Robolectric tests and 6 native Android emulator tests. Recognition of the
synthetic printed-ink sample also passed with no active network. A landscape
screenshot and keyboard screenshots in both orientations were inspected. Visible
pane and toolbar bounds were checked after the keyboard animation. Physical Tab S7+
checks remain outstanding.

## Recovery and limits

The library is one versioned JSON file in the app's private files directory. It
includes books, sections, trashed sections, text, date ranges and original pending
points, pressure and timestamps. Every save flushes a `.new` snapshot, then
atomically replaces the committed file. Recognized text and removal of its input
ink are committed together. Failed or empty recognition leaves pending ink intact.
A damaged committed file is reported and preserved rather than silently replaced.

This is not Windows feature parity yet. Shared text/ink undo-redo,
Windows ink/metadata migration, margin date annotations,
paper/font options and a polished tablet layout remain follow-up work. Visible
fading previews use bounded raster layers; at extreme input rates an oldest visual
fade can end early, while its original points remain available for recognition.

## Verification

`-Verify` builds the APK, runs unit and Robolectric tests, and runs Android lint.
Tests cover edit destinations, Unicode, recovery snapshots, changed input during
recognition, section isolation, trash, stylus pressure, cancellation, 12,000 samples
with intermediate frames, editing and Activity recreation. Robolectric tests use
a recognition test double: the SDK's optimized Android bytecode does not verify
on a desktop JVM. They do not establish native recognition or physical pen latency.

`DeviceSmokeTest` runs on an Android emulator/device and checks actual SDK startup,
editable UI/recreation, saving, model download, and recognition of synthetic printed
ink. Its model test needs internet on first use. Run it only against the intended
test device; it creates test content.

## Physical Tab S7+ checklist

- Write naturally with your palm on the screen. Check pressure and latency.
- Try quick lettering, cursive, long strokes, and writing during a prior fade.
- Test zero and three-second idle delays, instant and gradual fade, and Manual mode.
- Download English, disable internet, and recognize several phrases of your writing.
- Type before pending handwriting, then Save ink and check its insertion position.
- Rotate with pending ink; background and reopen the app; restart with unfinished ink.
- Check the Staedtler eraser if your pen has one, both orientations, and keyboard sizing.

Emulator and simulated pen tests do not replace these hands-on checks.
