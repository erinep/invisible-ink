# Invisible Ink for Android

Native tablet app targeting Samsung Tab S7+ with a Staedtler digital pen.
Windows remains separate and unchanged. Local work is on the android branch.

## Build and install

Use Java 17, Android SDK platform 35 and build tools. The Gradle 8.9 wrapper verifies
its distribution checksum. The project has an ignored workspace-local SDK/JDK.
Run `./Build-Android.ps1 -Verify` from the project root in PowerShell. It builds the
APK, runs JVM/Robolectric tests and Android lint. The APK is at
`Android/app/build/outputs/apk/debug/app-debug.apk`.

The archived v0.3 handoff copy (before the live USB toolbar updates) is `release/InvisibleInk-Android-v0.3.0/InvisibleInk.apk`.
Copy it to the tablet and open it in My Files. Install over the existing app to keep
its private library. Do not uninstall first. App identity and local debug signing key
are unchanged; this is a local test build, not a Play Store release.

## Writing and navigation

For direct USB testing, unlock the tablet and accept its USB debugging prompt.
Run `./Update-Tablet.ps1` from the project root to build, replace the installed app
with its data retained, and open it. With multiple devices, use `-Serial` to choose
the physical tablet. `-Verify` adds desktop tests/lint; `-SkipBuild` installs the
already-built APK. The helper never uninstalls or clears data. Native instrumentation
tests reset their test library and must not be run on a tablet containing real writing.

Create a named book from the library. Its optional first-section name defaults to
First section. Existing books, including untitled ones, are preserved.

Write provides the pen surface and a short excerpt of surrounding text, insertion
marker and paragraph number. Preview paragraph marks are not part of stored text.
A real switch between Write and Read labels changes modes. Read shows full editable prose: select a location or fix words there, then return
to Write to continue at that cursor. The Android Mix mode has been removed.

Sections appear as a flat tab strip at the top of the paper. The fixed left ‹ button
returns to notebook selection; + after the last section adds a named section.
Tap to switch without rebuilding the writing screen. Drag a tab horizontally to
reorder immediately; no long press is required. Dropping on the left/right half of
another tab inserts before/after it and saves. One insertion line follows the drop
edge and is excluded from the drag shadow. Screen readers retain earlier/later
actions. Library, New section, Manage sections, Writing settings and book renaming
are in the fixed top-right gear menu. Manage sections contains rename, recoverable trash and
restore. Keep at least one active section per book. Dark mode is in the library/settings.

Fingers do not draw. Completed pen strokes save in the background. Save ink explicitly
recognizes pending handwriting. Writing settings contains Manual mode, idle/fade
controls and the English model download. Download once online; recognition then
runs on the tablet. Without the model, original ink remains available for later use.
Automatic recognition waits for a sufficient pen pause and successful saving.

+ Paragraph inserts an explicit, undoable break and gives paragraph-number feedback.
Earlier pending ink stays before the break; subsequent ink follows it. Keyboard
Enter uses the same rule. Recognition line wrapping does not invent paragraphs.

Undo and Redo cover text edits, paragraphs, strokes, erasing and recognition. Undo
recognition restores original ink, pressure and insertion anchors. Restored history
pauses automatic recognition until new handwriting or an explicit Save ink action.
An outstanding recognition result cannot overwrite an undo. History survives section
switching and Activity recreation during this app session. It resets after process
restart and is bounded to 60 actions per section with a text memory budget. Paste
and paragraph actions stay separate from ordinary coalesced typing.

A pen eraser tap removes the last unrecognized stroke; this is undoable, not spatial
erasing. Automatic strike-through deletion and paragraph inference are not enabled:
uncertain gestures must not discard writing. See ANDROID_CORRECTION_DESIGN.md.
No custom spellchecker, automatic rewriting or cloud service has been added.

## Read editing bar (current USB build v0.4)

Read has a compact bar for B / I / U, Select all, Cut / Copy / Paste, bullets,
numbered lists and indentation. Select text before applying bold, italic or underline;
paragraph tools apply to the current or selected paragraphs. Undo/redo covers these
edits. Paste uses plain text; imported rich clipboard styling is not supported.
Fonts, colors, paragraph alignment and a full word-processing feature set are not
part of this first editing bar. Write keeps its uncluttered excerpt and ink surface.

Character formatting is saved as optional validated ranges alongside text and moves
with typing, deletion and recognition. Existing libraries without ranges open as
plain text. Native spans are rebuilt from that stored model on reopening, not kept
only in the view. Version code is now 4 (0.4.0), preventing ordinary installation of
older APKs over formatted writing. Use Update-Tablet.ps1 for the current build.

## Recovery and boundaries

The app's private versioned library JSON includes text, dates, settings, trash and
pending ink points/pressure/times. Saving flushes a new snapshot and atomically
replaces the committed file. Recognized text and removal of captured ink commit
together. Failed/empty recognition preserves ink. Corrupt libraries are reported
and preserved instead of silently reset. Date ranges remain metadata; Read shows
a section date summary rather than margin annotations.

Ordinary app pause/rotation preserves a partial stroke. Abrupt process loss during
a live stroke can lose samples not yet saved. Fading uses bounded raster layers;
an oldest visual fade can end early under extreme input, while raw ink is retained.

Export/import menus are hidden while the core writing structure is being refined.
Existing transfer implementation and recovery tests remain in the source. There is
no new export, Google Drive, sync or publishing work in this pass.

## Verification and remaining physical checks

See ANDROID_FOUNDATION_PLAN.md for exact checkpoints and ANDROID_HANDOFF.md for
current handoff evidence. JVM UI tests use a recognition test double; actual ML Kit
startup/recognition is verified separately on an API 33 Android emulator with native
instrumentation. DeviceSmokeTest creates test content and is for test devices only.
Its model needs internet on first download. It covers naming, sections/trash/restore,
settings, pressure, partial-stroke recovery, actual recognition, undo races, saving,
recreation, hidden transfer data safety and visible keyboard layouts in both orientations.

Emulator tests cannot establish Samsung/Staedtler pressure feel, palm behavior,
latency or accuracy on natural handwriting. On the Tab S7+, try natural cursive,
palm resting on paper, quick lettering, long strokes, zero/three-second idle delays,
Manual mode, offline recognition after download, pending ink while typing elsewhere,
rotation/reopening, undo/redo, and the pen's eraser if fitted. Check Samsung keyboard
sizing in both orientations. Windows ink/metadata migration, margin dates and more
paper/font options remain outside this foundation pass.
